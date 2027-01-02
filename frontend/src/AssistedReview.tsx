import {reviewEvidence} from "./reviewEvidence";
import { useEffect, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { ScanSearch, ArrowRight, Undo2, ExternalLink } from "lucide-react";
import { client, conversationId, request, save, useUI } from "./api";
import { Button } from "./components/ui/button";
import "./assisted.css";

type Item = {
  id: number;
  revision: number;
  title: string;
  chapter: string;
  edition?: string;
};
type Candidate = {
  id: number;
  title: string;
  format: string;
  provider?:string;
  authors?: string;
  year?: number;
  total?: number;
  url?: string;
  evidence: string;
  choice?: string;
  exact: boolean;
};
type Result = {
  suggestions: Candidate[];
  reason?: string;
  token?: string;
  manual?:boolean;
  error?: boolean;
};
type Row = Item & Result;
type Job={run?:string;at:number;whole:boolean;total:number;checked:number};
const jobPath="match-assist/job";
const limit = 12;
// Keep only previews in this tab's query cache. Never restore a confirmation or selection.
type ScanCheckpoint = {at:number; whole:boolean; begun:number; rows:Row[]};
const checkpointKey=()=>["match-preview",conversationId()];
function checkpoint(){
  if(!conversationId())return;
  const saved=client.getQueryData<ScanCheckpoint>(checkpointKey());
  if(saved && Date.now()-saved.begun < 18*60_000)return saved;
}
function discardCheckpoint(){client.removeQueries({queryKey:checkpointKey(),exact:true})}


function Choice({ candidate: c }: { candidate: Candidate }) {
  return (
    <div className="assistChoice">
      <strong>{c.title}</strong>
      {c.url && (
        <a
          href={c.url}
          target="_blank"
          rel="noopener noreferrer"
          aria-label={"Open " + c.title + " on its source"}
        >
          <ExternalLink size={15} />
        </a>
      )}
      <small>
        <span className="editionBadge">{c.provider||"Source unknown"}</span>{" "}
        {[c.format, c.year, c.authors, c.total && c.total + " chapters"]
          .filter(Boolean)
          .join(" · ")}
      </small>
      {c.evidence !== c.title && (
        <small>
          {c.exact ? "Alternative title" : "Similar to"} · {c.evidence}
        </small>
      )}
    </div>
  );
}

type FullReviewProps={id:number;done:(changed?:boolean)=>void};
export default function AssistedReview({Editor,tracked,external}:{tracked?:boolean;external?:boolean;Editor?:import("react").ComponentType<FullReviewProps>}={}) {
  const [resumeCount,offerResume]=useState(()=>checkpoint()?.rows.length??0);
  const begun=useRef(0);
  const [job,setJob]=useState<Job>();
  useEffect(()=>{
    const actor=conversationId();
    if(!actor)return;
    let gone=false;
    request<Job>(jobPath).then(data=>{if(!gone&&actor===conversationId())setJob(data)})
      .catch(()=>{if(!gone)tell("Saved review unavailable. Reload to try again.")});
    return ()=>{gone=true};
  },[]);
  async function discard(){
    setRunning(true);
    try{
      if(job?.run)await request(jobPath+"/discard","POST",{run:job.run});
      discardCheckpoint();setJob(undefined);offerResume(0);reset();
    }catch(e){tell((e as Error).message)}
    finally{setRunning(false)}
  }
  const [manualId,openManual]=useState<number>();
  function finishManual(changed?:boolean){
    if(changed){
      discardCheckpoint();
      select(prev=>prev.filter(id=>id!==manualId));
      setRows(prev=>prev.map(x=>x.id!==manualId?x:{...x,token:undefined,reason:"Updated separately",suggestions:[]}));
    }
    openManual(undefined);
  }
  const [editing,edit]=useState<Row>();
  function choose(r:Row,c:Candidate){
    if(!c.choice)return;
    if(manualTargets.has(c.id) && !(r.manual && r.suggestions[0]?.id===c.id)){
      tell("This edition was already chosen. Check the two titles before linking.");
      edit(undefined);
      return;
    }
    setRows(prev=>prev.map(x=>x.id!==r.id?x:{...x,manual:true,reason:undefined,token:c.choice,
      suggestions:[c,...x.suggestions.filter(y=>y.id!==c.id)]}));
    select(prev=>[...new Set([...prev,r.id])]);
    filterGroup("");
    edit(undefined);
  }
  const [queue, setQueue] = useState<Item[]>(),
    [offset, startAt] = useState(0),
    [rows, setRows] = useState<Row[]>([]),
    [running, setRunning] = useState(false),
    [paused, pause] = useState(false),
    [message, tell] = useState(""),
    [selected, select] = useState<number[]>([]),
    [confirm, confirming] = useState(false),
    [receipt, setReceipt] = useState<string[]>(),
    [whole, setWhole] = useState(false),
    [saved, setSaved] = useState<number[]>([]);
  const saving = useUI((s) => s.saving);
  const stop = useRef(false),
    sequence = useRef(0),
    panel = useRef<HTMLElement>(null);
  useEffect(
    () => () => {
      stop.current=true;
      sequence.current++;
    },
    [],
  );
  const entries = queue?.slice(offset,whole?undefined:offset + limit) ?? [];
  const targets=new Map<number,number>(),manualTargets=new Set<number>();
  for(const row of rows)if(row.token && row.suggestions[0]){
    const id=row.suggestions[0].id;
    if(row.manual)manualTargets.add(id);
    targets.set(id,(targets.get(id)??0)+1);
  }
  const duplicate=(r:Row)=>!!r.token && !r.manual && (targets.get(r.suggestions[0]?.id)??0)>1;
  const eligible = rows.filter((r) => r.token && !duplicate(r));
  const [group,filterGroup]=useState("")
  const evidenceFor=(r:Row)=>reviewEvidence(r,!!duplicate(r))
  const groups=[...new Set(rows.map(r=>evidenceFor(r).group))]
  const shown=tracked&&group&&groups.includes(group)?rows.filter(r=>evidenceFor(r).group===group):rows
  const picks = eligible.filter((r) => selected.includes(r.id));
  const finished = !!entries.length && rows.length === entries.length;
  function reset() {
    openManual(undefined);
    filterGroup("");
    edit(undefined);
    setRows([]);
    select([]);
    confirming(false);
    tell("");
    pause(false);
    setSaved([]);
    setReceipt(undefined);
    order([]);notes({});
  }
  async function load(restore=false,stored?:Job) {
    const seq = ++sequence.current;
    reset();
    setQueue(undefined);
    setWhole(false);
    startAt(0);
    setRunning(true);
    try {
      const list = await request<Item[]>("match-assist/queue");
      if (seq !== sequence.current) return;
      setQueue(list);
      if(stored?.run){
        if(list.slice(stored.at,stored.whole?undefined:stored.at+limit).length!==stored.total){
          tell("The list changed. Discard the old scan and check again.");return;
        }
        await scan(stored.at,false,stored,list);
        return;
      }
      const saved=restore?checkpoint():undefined;
      offerResume(0);
      if(saved && saved.rows.every((row,i)=>{
        const current=list[saved.at+i];
        return current && current.id===row.id && current.revision===row.revision &&
          current.title===row.title && current.edition===row.edition && current.chapter===row.chapter;
      })){
        startAt(saved.at);
        setWhole(saved.whole);
        begun.current=saved.begun;
        setRows(saved.rows);
        tell("Previous checks restored. Review your choices again before linking.");
      }else{
        discardCheckpoint();
        if(restore)tell("The list changed or the preview expired. Check the current list again.");
      }
    } catch (e) {
      if (seq === sequence.current) tell((e as Error).message);
    } finally {
      if (seq === sequence.current) setRunning(false);
    }
  }
  async function scan(at: number, resume = false,stored?:Job,source=queue) {
    if (!source || (running&&!stored)) return;
    const seq = ++sequence.current;
    stop.current = false;
    if (!resume) {
      reset();
      begun.current=Date.now();
      discardCheckpoint();
    }
    const owner=conversationId();
    const checked=resume?rows.slice():[];
    let cacheable=!checked.some(r=>r.error||r.manual);
    setRunning(true);
    pause(false);
    startAt(at);
    tell("");
    panel.current?.scrollIntoView?.({ block: "start" });
    let failures = 0;
    const all=stored?.whole??whole;
    setWhole(all);
    const list = source.slice(at, all?undefined:at + limit);
    let active=stored??(resume?job:undefined);
    if(owner&&!active?.run){
      try{
        if(job?.run&&job.checked&&!window.confirm("Replace the saved review with this scan?")){
          setRunning(false);return;
        }
        active=await request<Job>(jobPath,"POST",{at,whole:all,replace:job?.run});
        if(seq!==sequence.current||owner!==conversationId())return;
        setJob(active);
      }catch(e){tell((e as Error).message);setRunning(false);return}
    }
    if(stored)tell("Rechecking saved results. Choose titles again before linking.");
    for (const item of list.slice(resume ? rows.length : 0)) {
      if (stop.current || seq !== sequence.current) break;
      try {
        const data = await request<Result>(active?.run?jobPath+"/step":"match-assist/preview", "POST", {
          ...(active?.run?{run:active.run,position:checked.length}:{}),
          id: item.id,
          revision: item.revision,
        });
        if (seq !== sequence.current) return;
        checked.push({...item,...data});
        if(active?.run)setJob({...active,checked:Math.max(active.checked,checked.length)});
        const snapshot=checked.slice();
        setRows(snapshot);
        if(owner && owner===conversationId() && cacheable){
          client.setQueryData<ScanCheckpoint>(checkpointKey(),{at,whole,begun:begun.current,rows:snapshot});
        }
        failures = 0;
      } catch (e) {
        if (seq !== sequence.current) return;
        if(active?.run){
          tell((e as Error).message+" Resume to retry, or discard this scan.");
          break;
        }
        setRows((prev) => [
          ...prev,
          {
            ...item,
            suggestions: [],
            error: true,
            reason: (e as Error).message,
          },
        ]);
        cacheable=false;
        if (++failures >= 2) {
          tell("Two checks failed. Try again later or reload the list.");
          break;
        }
      }
    }
    if (seq === sequence.current) {
      setRunning(false);
      pause(false);
    }
  }
  const [recorded,record]=useState(false)
  const [ranking,rank]=useState(false)
  const busy=saving||ranking;
  const [priorities,order]=useState<number[]>([])
  const [advice,notes]=useState<Record<number,string>>({})
  async function prioritise(items=rows){
    const seq=sequence.current
    rank(true)
    try{
      const ranked:number[]=[]
      stop.current=false
      for(let offset=0;offset<items.length && !stop.current;offset+=limit){
      const group=items.slice(offset,offset+limit)
      tell("Comparing "+(offset+1)+"–"+(offset+group.length)+" of "+items.length)
      const evidence=group.map(r=>[
        duplicate(r)?"CONFLICT":!r.suggestions.length?"UNRESOLVED":r.suggestions.length>1?"AMBIGUOUS":r.suggestions[0].exact?"EXACT":"SIMILAR",
        /^\d+\.\d+$/.test(r.chapter)?"FRACTIONAL":/^\d*$/.test(r.chapter)?"STANDARD":"SPECIAL"
      ])
      const result=await request<{order:number[];assisted:boolean;notes:string[];answer:string}>("moriarty/review","POST",{rows:evidence,entries:group.map(r=>r.id)})
      if(sequence.current!==seq)return
      if(result.assisted){
        if(items.length>1)ranked.push(...result.order.map(i=>group[i].id))
        notes(prev=>({...prev,...Object.fromEntries(group.map((r,i)=>[r.id,result.notes[i]]))}))
      }
      tell(result.assisted?"AI suggestion · "+result.answer:"External analysis unavailable. Local checks remain in place.")
      if(!result.assisted)break
      }
      if(items.length>1&&ranked.length===items.length)order(ranked)
    }catch{if(seq===sequence.current)tell("Local checks remain available.")}
    finally{rank(false)}
  }
  async function apply() {
    if(running||busy)return;
    setRunning(true);
    discardCheckpoint();
    if(job?.run){
      try{await request(jobPath+"/discard","POST",{run:job.run});setJob(undefined)}
      catch(e){tell((e as Error).message);setRunning(false);return}
    }
    const receipts:string[]=[],linked:number[]=[];
    stop.current=false;
    for(let offset=0;offset<picks.length&&!stop.current;offset+=limit){
      const chunk=picks.slice(offset,offset+limit);
      const data = (await save(tracked?"moriarty/matches":"match-assist/apply",
        {tokens:chunk.map(p=>p.token)},"POST","")) as false|{receipt:string};
      if(!data||!data.receipt)break;
      receipts.push(data.receipt);
      linked.push(...chunk.map(p=>p.id));
      tell(linked.length+" of "+picks.length+" linked");
    }
    setRunning(false);pause(false);confirming(false);
    if(receipts.length){
      record(!!tracked);setReceipt(receipts);setSaved(linked);select([]);
    }
    tell(linked.length===picks.length?"":linked.length+" confirmed. Reload the list to check the rest before retrying.");
    panel.current?.scrollIntoView?.({block:"start"});
  }
  async function undo(){
    if(!receipt||running||busy)return;
    setRunning(true);
    const remaining=receipt.slice();
    stop.current=false;
    while(remaining.length && !stop.current){
      const id=remaining.at(-1)!;
      if(!await save(recorded?"moriarty/undo":"match-assist/undo",recorded?{batch:id,actions:[]}:{receipt:id},"POST","")){
        setReceipt(remaining);
        setSaved(saved.slice(0,remaining.length*limit));
        tell("Undo stopped at a changed batch. Check the remaining links individually.");
        pause(false);setRunning(false);return;
      }
      remaining.pop();
    }
    if(remaining.length){
      setReceipt(remaining);
      setSaved(saved.slice(0,remaining.length*limit));
      pause(false);setRunning(false);
      tell("Undo paused. Continue with the remaining links.");
      return;
    }
    await load();tell("Matches undone. Your list has been refreshed.");
  }
  return (
    <section
      ref={panel}
      className="panel stack small assist"
      aria-label="Assisted matching"
    >
      <div className="row between wrap">
        <h3 className="row">
          <ScanSearch size={19} />
          Assisted matching
        </h3>
        {!running && !confirm && !selected.length && (
          <Button disabled={busy} onClick={()=>load()}>
            {queue ? "Reload list" : "Review in batches"}
          </Button>
        )}
      </div>
      {job?.run&&!running&&!rows.length&&<div className="row wrap">
        <Button disabled={busy} onClick={()=>load(false,job)}>Resume saved review · {job.checked}/{job.total}</Button>
        <button onClick={()=>void discard()}>Discard scan</button>
      </div>}
      {!job?.run && !queue && !running && resumeCount>0 && <div className="row wrap">
        <Button disabled={busy} onClick={()=>load(true)}>Restore {resumeCount} checked</Button>
        <button onClick={()=>{discardCheckpoint();offerResume(0)}}>Discard scan</button>
      </div>}
      {queue && !running && !busy && !receipt && !confirm && rows.length>0 && <button
        onClick={()=>void discard()}>Discard scan</button>}
      {!queue ? (
        <small>
          Compare unlinked titles with the catalogue, including alternative names.
          You decide what to link.
        </small>
      ) : !queue.length ? (
        <p>No unlinked titles ready for review. Titles in Later stay there.</p>
      ) : (
        <>
          {!rows.length && !running && (
            <>
              <small>
                Review unmatched titles. Your names and progress stay as saved.
              </small>
              <label>
                Choose a batch
                <select
                  value={whole?-1:offset}
                  onChange={(e)=>{const at=Number(e.target.value);startAt(Math.max(at,0));setWhole(at<0)}}
                >
                  <option value={-1}>Whole list · {queue.length} titles</option>
                  {queue.map(
                    (entry, i) =>
                      i % limit === 0 && (
                        <option key={i} value={i}>
                          {i + 1}–{Math.min(queue.length, i + limit)} ·{" "}
                          {entry.title.slice(0, 42)}
                        </option>
                      ),
                  )}
                </select>
              </label>
            </>
          )}
          <div className="row wrap between">
            <span role="status">
              {running ? "Checking" : rows.length ? "Checked" : "Ready"}{" "}
              {rows.length || running
                ? rows.length + " of " + entries.length
                : queue.length + " titles"}
              {rows.length > 0 && !running && !receipt
                ? " · " + eligible.length + " eligible"
                : ""}
            </span>
            {running ? (
              <Button
                variant="outline"
                disabled={paused}
                onClick={() => {
                  stop.current = true;
                  pause(true);
                }}
              >
                {paused ? "Pausing…" : "Pause"}
              </Button>
            ) : !finished ? (
              <Button
                disabled={busy}
                onClick={() => scan(offset, rows.length > 0)}
              >
                {rows.length ? "Resume" : "Check " + entries.length + (entries.length===1?" title":" titles")}
              </Button>
            ) : null}
          </div>
          {running && <progress max={entries.length} value={rows.length} />}
          {receipt ? (
            <div className="row between wrap">
              <strong>{saved.length} linked</strong>
              <Button disabled={busy||running} variant="outline" onClick={undo}>
                <Undo2 size={15} />
                Undo batch
              </Button>
            </div>
          ) : (
            finished &&
            eligible.length > 0 && (
              <>
                {confirm ? (
                  <strong>
                    Link these {picks.length} titles? Check the editions before
                    saving.
                  </strong>
                ) : (
                  <label>
                    <input
                      type="checkbox"
                      checked={picks.length === eligible.length}
                      onChange={(e) =>
                        select(
                          e.target.checked ? eligible.map((r) => r.id) : [],
                        )
                      }
                    />
                    Select all eligible matches
                  </label>
                )}
                <small>
                  Quick picks require your choice. Check each author and format.
                  Approvals expire after 30 minutes.
                </small>
              </>
            )
          )}
          {tracked&&finished&&!confirm&&!receipt&&<div className="caseEvidence stack small">
            <strong>Moriarty · {rows.filter(r=>duplicate(r)||!r.token).length} need closer review</strong>
            <small>{rows.filter(r=>duplicate(r)).length} repeated targets · {rows.filter(r=>r.suggestions.length>1).length} with alternatives · {rows.filter(r=>r.chapter&&!/^\d+$/.test(r.chapter)).length} non-whole labels. Check editions and special chapters individually. Confirmed links appear in your action history.</small>
            <div className="row wrap" aria-label="Review groups">
              {["",...groups].map(g=><button key={g} aria-pressed={g===group} onClick={()=>filterGroup(g)}>{g||"All"} · {rows.filter(r=>!g||evidenceFor(r).group===g).length}</button>)}
            </div>
            <div className="row wrap">
              <button disabled={!eligible.some(r=>shown.includes(r))} onClick={()=>select([...new Set([...selected,...eligible.filter(r=>shown.includes(r)).map(r=>r.id)])])}>Select eligible in view</button>
              <button onClick={()=>select(selected.filter(id=>!shown.some(r=>r.id===id)))}>Skip group</button>
            </div>
            <small>Skipping leaves the entries unlinked for future review. Select all eligible matches above includes hidden groups.</small>
            {external&&rows.length>1&&<button disabled={ranking||!!priorities.length} onClick={()=>prioritise()}>{ranking?"Comparing…":"Investigate this batch with AI"}</button>}
            {ranking&&<button onClick={()=>{stop.current=true}}>Stop after this group</button>}
          </div>}
          {(confirm ? picks : priorities.length?[...shown].sort((a,b)=>priorities.indexOf(a.id)-priorities.indexOf(b.id)):shown).map((r) => {
            const [first, ...others] = r.suggestions;
            const reason = duplicate(r)
              ? "Same result for two entries"
              : r.reason;
            return (
              <article key={r.id} className="assistRow">
                <div className="assistPair">
                  <div>
                    <strong>{r.title}</strong>
                    {external&&!confirm&&!r.error&&<button type="button" disabled={ranking||running} onClick={()=>prioritise([r])}>Investigate with AI</button>}
                    {external&&advice[r.id]&&<small>AI suggestion · {advice[r.id]}</small>}
                    <small>
                      {[r.edition, r.chapter ? "Ch. " + r.chapter : "Unread"]
                        .filter(Boolean)
                        .join(" · ")}
                    </small>
                  </div>
                  {first && (
                    <>
                      <ArrowRight size={16} aria-hidden />
                      <Choice candidate={first} />
                    </>
                  )}
                </div>
                {tracked&&<small><strong>{evidenceFor(r).group}</strong> · {evidenceFor(r).reason}</small>}
                {others.length > 0 && !confirm && (
                  <details>
                    <summary>Other possibilities ({others.length})</summary>
                    {others.map((c, i) => (
                      <Choice key={i} candidate={c} />
                    ))}
                  </details>
                )}
                <div className="row wrap between">
                  {saved.includes(r.id) ? (
                    <strong>Linked</strong>
                  ) : reason ? (
                    <small>{reason}</small>
                  ) : r.token && !receipt && !confirm && finished ? (
                    <label>
                      <input
                        type="checkbox"
                        checked={selected.includes(r.id)}
                        aria-label={"Link " + r.title}
                        onChange={(e) =>
                          select(
                            e.target.checked
                              ? [...selected, r.id]
                              : selected.filter((id) => id !== r.id),
                          )
                        }
                      />
                      {r.manual?"Your choice":first?.title === first?.evidence
                        ? "Exact title"
                        : "Exact alternative"}
                    </label>
                  ) : null}
                  {!confirm && !receipt && finished && !!first && (
                    <Button variant="outline" disabled={busy} onClick={()=>edit(r)}>Compare & choose</Button>
                  )}
                  {!confirm && Editor && !saved.includes(r.id) && r.reason!=="Updated separately" ? (
                    <Button variant="outline" disabled={busy||running} onClick={()=>openManual(r.id)}>Search manually</Button>
                  ) : !confirm && (
                    <Link
                      target="_blank"
                      rel="noopener"
                      to={
                        "/title/" +
                        r.id +
                        (saved.includes(r.id)||r.reason==="Updated separately" ? "" : "?match=1")
                      }
                    >
                      {saved.includes(r.id)||r.reason==="Updated separately"
                        ? "View title"
                        : "Review separately"}{" "}
                      ↗
                    </Link>
                  )}
                </div>
              </article>
            );
          })}
          {!running && (
            <div className="row wrap between">
              {confirm ? (
                <>
                  <Button
                    variant="outline"
                    disabled={busy}
                    onClick={() => confirming(false)}
                  >
                    Back
                  </Button>
                  <Button disabled={busy || running || !picks.length} onClick={apply}>
                    Confirm links
                  </Button>
                </>
              ) : picks.length ? (
                <Button
                  disabled={busy}
                  onClick={() => {
                    confirming(true);
                    panel.current?.scrollIntoView?.({ block: "start" });
                  }}
                >
                  Review selection ({picks.length})
                </Button>
              ) : (
                finished && (
                  <>
                    {!receipt && (
                      <Button
                        variant="outline"
                        disabled={busy}
                        onClick={() => scan(offset)}
                      >
                        Recheck batch
                      </Button>
                    )}
                    {!whole && offset + limit < queue.length && (
                      <Button
                        disabled={busy}
                        onClick={() => scan(offset + limit)}
                      >
                        Check next batch <ArrowRight size={16} />
                      </Button>
                    )}
                  </>
                )
              )}
            </div>
          )}
          {receipt && (
            <small>
              Undo this batch here before moving on. Unchanged links can also be
              undone individually in Match Review.
            </small>
          )}
        </>
      )}
      {manualId!=null&&Editor&&<ManualDialog close={()=>openManual(undefined)}>
        <Editor id={manualId} done={finishManual}/>
      </ManualDialog>}
      {editing && <Compare row={editing} close={()=>edit(undefined)}
        choose={c=>choose(editing,c)} blocked={id=>rows.some(x=>x.id!==editing.id&&selected.includes(x.id)&&x.suggestions[0]?.id===id)}/>}
      {message && <p role="alert">{message}</p>}
    </section>
  );
}

function ManualDialog({close,children}:{close:()=>void;children:import("react").ReactNode}){
  const ref=useRef<HTMLDialogElement>(null);
  useEffect(()=>{ref.current?.showModal()},[]);
  return <dialog ref={ref} className="discoveryDetail manualDialog" aria-label="Manual match" onCancel={close}>
    {children}
  </dialog>
}

function Compare({row,close,choose,blocked}:{row:Row;close:()=>void;choose:(c:Candidate)=>void;blocked:(id:number)=>boolean}){
  const ref=useRef<HTMLDialogElement>(null);
  useEffect(()=>{ref.current?.showModal()},[]);
  return <dialog className="discoveryDetail assistDialog" ref={ref} onCancel={close}
    aria-label="Compare editions" onClick={e=>{if(e.target===ref.current)close()}}>
    <section className="stack">
      <div className="row between"><h2>Compare editions</h2><Button variant="outline" onClick={close}>Close</Button></div>
      <div><small>In your library · {row.edition||"Format unknown"} · {row.chapter||"Unread"}</small><h3>{row.title}</h3></div>
      {row.suggestions.map(c=><article key={c.id} className="assistRow">
        <Choice candidate={c}/>
        {blocked(c.id)?<small>Already selected for another title</small>:c.choice?
          <Button onClick={()=>choose(c)}>Choose this {c.format}</Button>:<small>Needs a separate review. Check format, chapter or a previous link.</small>}
      </article>)}
      <small>You’ll review the batch before saving. Your title and reading progress stay the same.</small>
    </section>
  </dialog>
}
