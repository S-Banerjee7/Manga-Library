import {compareThemes,readingPlan} from "./readingTools";
import { Professor } from "./Professor";
import { useState, useEffect, useRef } from "react";
import { Link } from "react-router-dom";
import { ArrowUp, ChevronDown, RotateCcw, X } from "lucide-react";
import { notify, conversationId, useUI, useData, save, request, type Comic } from "./api";
import "./moriarty.css";

type Policy = {
  global: boolean; minutes?:number; exchanges?:number;
  enabled: boolean;
  personal: boolean;
  external: boolean;
  guide: boolean;
  taste: boolean;
  review: boolean;
};
export function useMoriarty() {
  const data = useData<Policy>("moriarty", 60000).data;
  return data?.global && data.enabled ? data : undefined;
}
export function Signature() {
  return <Professor />;
}
export function Explain({focus,subject}:{focus:"taste"|"source"|"chapters"|"catalogue";subject:number}){
  const policy=useMoriarty();
  const [note,show]=useState(""),[busy,set]=useState(false);
  if(!policy?.external || (focus==="taste" ? !policy.personal||!policy.taste : !policy.review||focus==="chapters"&&!policy.personal))return null;
  async function explain(){

    set(true);
    try{
      const value=await request<Reply>("moriarty/ask","POST",{focus,subject,external:true});
      show((value.assisted?"AI suggestion · ":"")+value.answer);
    }catch(err){show((err as Error).message);}
    finally{set(false);}
  }
  return <div className="stack small">
    <button type="button" className="casePill" disabled={busy} onClick={explain}><Signature />
      {busy?"Checking evidence…":focus==="taste"?"Explain this fit with AI":focus==="catalogue"?"Investigate this edition with AI":"Compare saved sources with AI"}
    </button>
    {note&&<p role="status">{note}</p>}
  </div>
}
type Taste = {
  score: number | null;
  verdict: string;
  matches: string[];
  cautions: string[];
  confidence: string;
};
export function TasteAnalysis({ id }: { id: number }) {
  const policy = useMoriarty();
  const [open, set] = useState(false);
  const [busy, wait] = useState(false);
  const [result, show] = useState<Taste>();
  const [error, warn] = useState("");
  if (!policy?.taste || !policy.personal) return null;
  async function inspect() {
    if (open || result) {
      set(!open);
      return;
    }
    wait(true);
    warn("");
    try {
      show(await request<Taste>("moriarty/taste/" + id));
      set(true);
    } catch {
      warn("I couldn’t verify this edition. Try again later.");
    } finally {
      wait(false);
    }
  }
  const n = result?.score;
  return (
    <div className="caseTaste">
      <button
        className="casePill"
        disabled={busy}
        onClick={inspect}
        aria-expanded={open}
      >
        {n != null ? (
          <strong className={n >= 70 ? "high" : n <= 35 ? "low" : "mid"}>
            {n}%
          </strong>
        ) : (
          <Signature />
        )}
        {busy ? "Comparing…" : "Taste Analysis"} <ChevronDown size={14} />
      </button>
      {error && <small role="status">{error}</small>}
      {open && result && (
        <div className="caseEvidence stack small">
          <b>{result.verdict}</b>
          {result.matches.length > 0 && (
            <p>In your favour · {result.matches.join(" · ")}</p>
          )}
          {result.cautions.length > 0 && (
            <p>Possible reservations · {result.cautions.join(" · ")}</p>
          )}
          <small>
            {result.confidence} · An estimate from shared genres, tags, creators
            and format. Missing metadata can change the result.
          </small>
          <Explain key={id} focus="taste" subject={id}/>
        </div>
      )}
    </div>
  );
}

type EntryChoice = {
  id: number;
  revision: number;
  title: string;
  shelves?: string;
  chapter?: string;
  latest?: string;
};
type Reply = {
  assisted?: boolean;
  notes?: string[];
  answer: string;
  route?: string;
  hits?: Comic[];
  entries?: EntryChoice[];
};
function CompareResults({hits,personal}:{hits:Comic[];personal:boolean}){
  const [ids,choose]=useState<number[]>([]);
  const [fit,setFit]=useState<Record<number,Taste>>({});
  const [busy,setBusy]=useState(false);
  const [error,warn]=useState(false);
  const selected=hits.filter(c=>ids.includes(c.id));
  const {common,differences}=compareThemes(selected);
  const scored=selected.filter(c=>fit[c.id]?.score!=null)
    .sort((a,b)=>fit[b.id].score!-fit[a.id].score!);
  const best=scored.length===selected.length && scored.length>1 && fit[scored[0].id].score!>=60 &&
    fit[scored[0].id].score!>fit[scored[1].id].score! ?scored[0]:undefined;
  async function compare(){
    warn(false);setBusy(true);
    try{
      const pairs=await Promise.all(selected.map(async c=>[c.id,fit[c.id]??await request<Taste>("moriarty/taste/"+c.id)] as const));
      setFit(Object.fromEntries(pairs));
    }catch{warn(true)}
    finally{setBusy(false)}
  }
  return <details className="caseEvidence">
    <summary>Compare titles</summary>
    <div className="stack small">
      <small>Choose two or three editions.</small>
      {hits.map(c=><label key={c.id}><input type="checkbox" checked={ids.includes(c.id)}
        disabled={busy || (ids.length===3&&!ids.includes(c.id))}
        onChange={ev=>{warn(false);choose(ev.target.checked?[...ids,c.id]:ids.filter(id=>id!==c.id))}}/>
        {c.title} · {c.format}</label>)}
      {selected.length>1&&<>
        {common.length>0&&<p>Shared themes · {common.join(", ")}</p>}
        {selected.map((c,i)=><div key={c.id}>
          <strong>{c.title}</strong>
          <p>{[c.format,c.authors,c.publication,c.total!=null?c.total+" chapters listed":"",differences[i].join(", ")].filter(Boolean).join(" · ")}</p>
          {personal&&fit[c.id]&&<small>{fit[c.id].score!=null?fit[c.id].score+"% fit · ":""}
            {fit[c.id].verdict} {fit[c.id].confidence}</small>}
        </div>)}
        {personal&&selected.some(c=>!fit[c.id])&&<button className="casePill" disabled={busy} onClick={compare}>
          {busy?"Comparing…":"Compare my fit"}</button>}
        {error&&<small>Fit unavailable. Check the editions and try again.</small>}
        {personal&&best&&<p>Start with {best.title}. {fit[best.id].matches.slice(0,2).join(" · ")}</p>}
      </>}
    </div>
  </details>
}

function ReadingPlan({entries,close}:{entries:EntryChoice[];close:()=>void}){
  const [budget,change]=useState(5);
  const {plan,unknown,total}=readingPlan(entries,budget);
  return <details className="caseEvidence">
    <summary>Plan a reading session</summary>
    <div className="stack small">
      <label>Chapter budget<select value={budget} onChange={e=>change(Number(e.target.value))}>
        {[1,3,5,10,20].map(n=><option key={n}>{n}</option>)}
      </select></label>
      {total>0&&<small>About {total} chapters across these results. Shortest gaps first, assuming consecutive numbers.</small>}
      {plan.map(r=><Link key={r.id} to={"/title/"+r.id} onClick={close}><strong>{r.title}</strong>
        <small>From Ch. {r.chapter} · Read {r.amount} of about {r.gap}</small></Link>)}
      {unknown>0&&<small>Check numbering manually for {unknown} of {entries.length} titles.</small>}
      <small>Links can be incomplete. Planning leaves your progress unchanged.</small>
    </div>
  </details>
}

function Prepare({ entries }: { entries: EntryChoice[] }) {
  const { data } = useData<Record<string, number>>("collections");
  const [name, set] = useState(""),
    [picked, choose] = useState<number[]>([]),
    [done, finish] = useState(false);
  const selection = entries.filter((e) => picked.includes(e.id));
  if (done)
    return (
      <small role="status">
        Saved. You can undo this in Settings → Moriarty.
      </small>
    );
  if (!entries.length) return null;
  return (
    <div className="stack small">
      <label>
        Existing collection
        <select
          value={name}
          onChange={(e) => {
            set(e.target.value);
            choose([]);
          }}
        >
          <option value="">Choose a collection</option>
          {Object.keys(data || {}).map((n) => (
            <option key={n}>{n}</option>
          ))}
        </select>
      </label>
      {entries.map((e) => (
        <label key={e.id} className="row">
          <input
            type="checkbox"
            checked={picked.includes(e.id)}
            disabled={!name || e.shelves?.split(", ").includes(name)}
            onChange={(ev) =>
              choose(
                ev.target.checked
                  ? [...picked, e.id]
                  : picked.filter((i) => i !== e.id),
              )
            }
          />
          <Link to={"/title/" + e.id}>
            {e.title}
            {e.latest ? " · " + (e.chapter || "Unread") + " → " + e.latest : ""}
          </Link>
        </label>
      ))}
      <button
        disabled={!selection.length}
        className="casePill"
        onClick={async () => {
          if (
            confirm(
              "Add to “" +
                name +
                "”?\n" +
                selection.map((e) => e.title).join("\n"),
            ) &&
            (await save("moriarty/collection", {
              shelf: name,
              entries: selection.map(({ id, revision }) => ({ id, revision })),
            }))
          )
            finish(true);
        }}
      >
        Add {selection.length || "selection"} to collection
      </button>
    </div>
  );
}

const steps = [
  [
    "A second opinion",
    "Try “Find fantasy manhwa”. Choose Compare titles to look at two or three editions, or ask about a single result.",
  ],
  [
    "Read the evidence",
    "Open Taste Analysis for a personal estimate. Ask “Unread chapters” and choose Plan a reading session to fit a few chapters into your day.",
  ],
  [
    "Retain control",
    "Choose titles before confirming a collection or match. Review and undo eligible changes in Settings → Moriarty. A later edit protects that title.",
  ],
  [
    "Your choices",
    "Change external AI in Settings. Start a new conversation to clear the current one.",
  ],
];
function Tour({ close }: { close: () => void }) {
  const [step, advance] = useState(0);
  return (
    <section className="caseEvidence caseGuide stack" aria-live="polite">
      <Professor portrait />
      <small>
        FIELD GUIDE · {step + 1} / {steps.length}
      </small>
      <div className="caseGuideText">
        {steps.map(([heading,body],i)=><div key={heading} aria-hidden={step!==i}>
          <h3>{heading}</h3><p>{body}</p>
        </div>)}
      </div>
      <div className="row between">
        <button onClick={close}>Skip</button><button disabled={!step} onClick={()=>advance(step-1)}>Previous</button>
        <button
          className="casePill"
          onClick={() =>
            step === steps.length - 1 ? close() : advance(step + 1)
          }
        >
          {step === steps.length - 1 ? "Finish" : "Next"}
        </button>
      </div>
    </section>
  );
}
type Exchange={q:string;prompt?:string;reply:Reply};
function recentQuestions(thread:Exchange[]){
  const recent=thread.slice(-3).map(t=>t.prompt??t.q);
  // Keep an older search with its exclusions, without sending an old transcript.
  const search=thread.slice(0,-3).findLast(t=>t.reply.hits?.length);
  if(search)recent.unshift((search.prompt??search.q).slice(0,160));
  return recent;
}
const memoryKey="glypharyn.conversation";
function recalled(owner:string,subject:number|undefined,minutes:number,limit:number):{
  thread:Exchange[];at:number;context?:number;focusName?:string;
}{
  if(!conversationId())return {thread:[],at:0};
  try{
    const old=JSON.parse(sessionStorage.getItem(memoryKey)||"null");
    if(!old)return {thread:[],at:0};
    if(old.owner!==owner || !(Date.now()-old.at<Math.min(old.ttl,minutes*60000))){
      sessionStorage.removeItem(memoryKey);
    }else if(Array.isArray(old.thread) && (subject===undefined || old.context===subject)){
      return {at:old.at,thread:old.thread.slice(-limit),context:old.context,focusName:old.focusName};
    }
  }catch{ /* Browser storage may be disabled. */ }
  return {thread:[],at:0};
}
export function Assistant({
  initial = "", subject, title,
  close,
}: {
  initial?: string; subject?:number; title?:string;
  close: () => void;
}) {
  const policy = useMoriarty();
  const ref = useRef<HTMLDialogElement>(null);
  const owner=[conversationId(),policy?.personal,policy?.external].join(":");
  const [initialHistory]=useState(()=>recalled(owner,subject,policy?.minutes??120,policy?.exchanges??20));
  const [question, type] = useState(initial),
    [busy, wait] = useState(false),
    [context, scopeTitle]=useState(subject??(initial?undefined:initialHistory.context));
  const [focusName,renameFocus]=useState(title??initialHistory.focusName);
  const scope=[conversationId(),context??"general",policy?.personal,policy?.external].join(":");

  const snapshot=useRef(initial && subject==null && initialHistory.context!=null?{at:0,thread:[] as Exchange[]}:initialHistory);
  const [thread, set] = useState<Exchange[]>(snapshot.current.thread);
  const version = useRef(0);
  const log = useRef<HTMLDivElement>(null);
  const currentScope=useRef(scope);
  useEffect(()=>{
    if(currentScope.current!==scope){
      currentScope.current=scope;
      clear();
    }
  },[scope]);
  function clear() {
    version.current++;
    snapshot.current={thread:[],at:0};
    try{sessionStorage.removeItem(memoryKey)}catch{}
    set([]);
    type("");
    wait(false);
  }
  useEffect(() => {
    const dialog=ref.current;
    dialog?.showModal();
    const viewport=window.visualViewport;
    function fit(){
      if(!dialog||!viewport)return;
      dialog.style.setProperty("--available-height",viewport.height+"px");
      dialog.style.setProperty("--visible-top",viewport.offsetTop+"px");
    }
    fit();
    viewport?.addEventListener("resize",fit);
    viewport?.addEventListener("scroll",fit);
    return () => {
      viewport?.removeEventListener("resize",fit);
      viewport?.removeEventListener("scroll",fit);
      version.current++;
    };
  }, []);
  useEffect(() => {
    if (!policy?.guide) close();
  }, [!!policy?.guide]);
  useEffect(() => {
    if (!thread.length) return;
    log.current?.scrollTo({ top: log.current.scrollHeight });
    const timer = setTimeout(()=>{clear();scopeTitle(undefined);renameFocus(undefined)}, Math.max(0,snapshot.current.at+(policy?.minutes??120)*60000-Date.now()));
    return () => clearTimeout(timer);
  }, [thread,policy?.minutes]);
  async function ask(text: string, external = !!policy?.external) {
    if (!text.trim() || busy) return;
    const ticket = ++version.current;
    const previous=thread.findLast(turn=>turn.reply.hits?.length);
    const lastSearch=previous?.prompt??previous?.q??"";
    const query =
      previous?.reply.hits?.length &&
      /^compare (the )?(first two|them)$/i.test(text.trim()) &&
      previous.reply.hits.length >= 2
        ? "Compare " +
          previous.reply.hits[0].title +
          " vs " +
          previous.reply.hits[1].title
        : previous &&
            /^(only |just )?(manga|manhwa|novel|manhua|completed)$/i.test(
              text.trim(),
            ) &&
            previous.reply.hits?.length
          ? (lastSearch + " " + text.trim().split(" ").at(-1))
          : previous?.reply.hits?.length && /^(remove .*?with |without |exclude |no )/i.test(text.trim())
          ? (lastSearch+" without "+text.trim().replace(/^(remove .*?with |without |exclude |no )/i,""))
          : text.trim();

    if(query.length>240){
      notify("Try a shorter question.");
      return;
    }
    wait(true);
    type("");
    let reply: Reply;
    try {
      reply = await request<Reply>("moriarty/ask", "POST", {
        text: query,
        focus:"chat",subject:context,
        previous:recentQuestions(thread),
        candidates:context==null?previous?.reply.hits?.map(h=>h.id).slice(0,8):undefined,
        external,
      });
    } catch (e) {
      reply = { answer: (e as Error).message };
    }
    if (ticket === version.current) {
      const next=[...thread,{q:text.trim(),prompt:query,reply}].slice(-(policy?.exchanges??20));
      snapshot.current={thread:next,at:Date.now()};
      if(conversationId())try{sessionStorage.setItem(memoryKey,JSON.stringify({...snapshot.current,owner,context,focusName,ttl:(policy?.minutes??120)*60000}))}catch{}
      set(next);
      wait(false);
    }
  }
  return (
    <dialog
      ref={ref}
      className="caseDialog"
      aria-label="Ask Moriarty"
      onCancel={close}
      onClick={(e) => {
        if (e.target === e.currentTarget) close();
      }}
    >
      <section className="stack">
        <div className="row between">
          <h2 className="row">
            <Signature /> Moriarty
          </h2>
          <div className="row">

            <button aria-label="New conversation" title="New conversation" onClick={()=>{clear();scopeTitle(undefined);renameFocus(undefined)}}>
              <RotateCcw />
            </button>
            <button onClick={close} aria-label="Close Moriarty">
              <X />
            </button>
          </div>
        </div>
        {context!=null&&<button className="caseScope" aria-label="Leave title conversation" onClick={()=>{clear();scopeTitle(undefined);renameFocus(undefined)}}>{focusName} ×</button>}
          <>
            <div className="caseLog stack" ref={log} role="log">
              {!thread.length && (
                <>
                  <Professor portrait />
                  <h3>What shall we investigate?</h3>
                  <p>Give me a title, a theme or a question about Glypharyn.</p>
                  <div className="row wrap">
                    {[
                      "Find fantasy manhwa",
                      ...(policy?.personal
                        ? [
                            "My unread",
                            "Unread chapters",
                            "My picks",
                            "My stats",
                          ]
                        : []),
                      "How do I connect Lily?",
                    ].map((s) => (
                      <button
                        key={s}
                        className="casePill"
                        onClick={() => ask(s)}
                      >
                        {s}
                      </button>
                    ))}
                  </div>
                </>
              )}
              {thread.map(({ q, reply }, i) => (
                <article className="stack small" key={i + q}>
                  <small className="caseQuestion">{q}</small>
                  {reply.assisted&&<small>AI interpretation · Check against the records below</small>}
                  <p>{reply.answer}</p>
                  {reply.hits && reply.hits.length>1&&<CompareResults hits={reply.hits} personal={!!(policy?.personal&&policy.taste)}/>}
                  {policy?.personal && reply.entries?.some(e=>e.latest)&&<ReadingPlan entries={reply.entries} close={close}/>}
                  {reply.hits?.map((c,index) => (
                    <div className="caseHit" key={c.id}>
                    <Link
                      onClick={close}
                      to={
                        "/discover/" +
                        (c.format || "manga") +
                        "?q=" +
                        encodeURIComponent(c.title) +
                        "&cached=true"
                      }
                    >
                      <strong>{c.title}</strong><small>{c.format}</small>
                      <small>{reply.notes?.[index] || c.reason || c.genres}</small>
                    </Link>
                    <button type="button" aria-label={"Ask about "+c.title} disabled={busy} onClick={()=>{
                      clear();scopeTitle(c.id);renameFocus(c.title);
                      ref.current?.querySelector("input")?.focus();
                    }}>Ask about this title</button>
                    </div>
                  ))}
                  {reply.entries && policy?.personal && (
                    <Prepare entries={reply.entries} />
                  )}
                  {reply.route && (
                    <Link to={reply.route} onClick={close}>
                      Open {reply.route.split(/[/?#]/)[1]} →
                    </Link>
                  )}
                </article>
              ))}
              {busy && <p role="status">Checking the evidence…</p>}
            </div>
            <form
              onSubmit={(e) => {
                e.preventDefault();
                void ask(question);
              }}
              className="row"
            >
              <input
                maxLength={240}
                aria-label="Question"
                value={question}
                onChange={(e) => type(e.target.value)}
                placeholder="Ask Moriarty…"
                autoFocus
              />
              <button
                className="casePill"
                disabled={busy || !question.trim()}
                aria-label="Send question"
              >
                <ArrowUp />
              </button>
            </form>
          </>
      </section>
    </dialog>
  );
}
export function AskButton({
  initial = "", subject, title,
  label = "Ask Moriarty",
  personal = false,
}: {
  initial?: string; subject?:number; title?:string;
  label?: string;
  personal?:boolean;
}) {
  const policy = useMoriarty();
  const [open, set] = useState(false);
  if (!policy?.guide || (personal&&!policy.personal)) return null;
  return (
    <>
      <button className="casePill" onClick={() => set(true)}>
        <Signature />
        {label}
      </button>
      {open && (
        <Assistant
          key={String(policy.personal)}
          initial={initial} subject={subject} title={title}
          close={() => set(false)}
        />
      )}
    </>
  );
}

type Action = {
  id: number;
  batch: string;
  title: string;
  approved: string;
  undone?: string;
  eligible: number;
  linked?: string;
  shelf?: string;
};
function History() {
  const { data } = useData<Action[]>("moriarty/history");
  const [ids, pick] = useState<number[]>([]);
  if (!data?.length) return <small>No recorded changes.</small>;
  return (
    <div className="stack">
      {[...new Set(data.map((a) => a.batch))].map((batch) => {
        const rows = data.filter((a) => a.batch === batch);
        const selected = rows.filter((a) => a.eligible && ids.includes(a.id));
        return (
          <article key={batch} className="caseEvidence stack small">
            <small>
              Approved · {new Date(rows[0].approved).toLocaleString()}
            </small>
            {rows.map((a) => (
              <label key={a.id} className="row">
                <input
                  type="checkbox"
                  disabled={!a.eligible}
                  checked={!!a.eligible && ids.includes(a.id)}
                  onChange={(e) =>
                    pick(
                      e.target.checked
                        ? [...ids, a.id]
                        : ids.filter((n) => n !== a.id),
                    )
                  }
                />
                {a.title} ·{" "}
                {a.shelf ? "Added to " + a.shelf : "Unlinked → " + a.linked}{" "}
                {a.undone
                  ? "· Undone"
                  : !a.eligible
                    ? "· Changed since approval"
                    : ""}
              </label>
            ))}
            {rows.some((a) => a.eligible) && (
              <button
                onClick={async () => {
                  if (
                    confirm(
                      "Undo these changes?\n" +
                        (selected.length
                          ? selected
                          : rows.filter((a) => a.eligible)
                        )
                          .map((a) => a.title)
                          .join("\n"),
                    ) &&
                    (await save(
                      "moriarty/undo",
                      {
                        batch,
                        actions: (selected.length
                          ? selected
                          : rows.filter((a) => a.eligible)
                        ).map((a) => a.id),
                      },
                      "POST",
                      "Changes undone",
                    ))
                  )
                    pick([]);
                }}
              >
                {selected.length
                  ? "Undo selected (" + selected.length + ")"
                  : "Undo all eligible in batch"}
              </button>
            )}
          </article>
        );
      })}
    </div>
  );
}
export function MoriartyPower({global=false,enabled,change,disabled=false}:{
  global?:boolean;enabled:boolean;change:()=>void;disabled?:boolean;
}){
  const busy=useUI(s=>s.saving);
  return <button type="button" className="professorSwitch" role="switch"
    aria-checked={enabled} aria-label={global?"Moriarty for everyone":"Moriarty for my account"}
    onClick={change} disabled={disabled||busy}>
    <Professor />
    <span className="powerName">Moriarty<small>{global?"Everyone":"My account"}</small></span>
    <span className="powerState">{enabled?"On":"Off"}</span>
    <span className="powerTrack" aria-hidden="true"/>
  </button>;
}
export function MoriartySettings() {
  const { data: p } = useData<Policy>("moriarty");
  const [history, open] = useState(false), [guide,showGuide]=useState(false);
  const busy=useUI(s=>s.saving);
  if (!p) return null;
  function change(k:"enabled"|"personal"|"external"){
    if(!p)return;
    void save("moriarty",{enabled:p.enabled,personal:p.personal,
      external:p.external,[k]:!p[k]},"PUT");
  }
  return (
    <section className="panel stack" id="moriarty" aria-label="Moriarty">
      <MoriartyPower enabled={p.enabled} change={()=>change("enabled")}/>
      {!p.global&&<small>Paused by the administrator. Your choice is saved.</small>}
      {p.enabled&&<>

        <label className="row"><input type="checkbox" disabled={busy} checked={p.external}
          onChange={()=>change("external")}/>Use external AI</label>
      </>}
      {guide&&<Tour close={()=>showGuide(false)}/>}
      <div className="row wrap">
        <AskButton />
        <button aria-expanded={guide} onClick={()=>showGuide(!guide)}>Moriarty guide</button>
        <button onClick={() => open(!history)} aria-expanded={history}>
          Action history & undo
        </button>
      </div>
      {history && <History />}
    </section>
  );
}

export function PageFit({ ids }: { ids: number[] }) {
  const policy = useMoriarty();
  const [busy, wait] = useState(false);
  const [report, set] = useState<{
    count: number;
    themes: string[];
    matches: { id: number; title: string; taste: Taste }[];
  }>();
  const [err, warn] = useState("");
  if (!ids.length || !policy?.personal || !policy.taste) return null;
  return (
    <div className="stack small">
      <div>
        <button
          className="casePill"
          disabled={busy}
          aria-expanded={!!report}
          onClick={async () => {
            if (report) {
              set(undefined);
              return;
            }
            wait(true);
            warn("");
            try {
              set(
                await request<NonNullable<typeof report>>(
                  "moriarty/highlights",
                  "POST",
                  ids.slice(0, 60),
                ),
              );
            } catch (e) {
              warn((e as Error).message);
            } finally {
              wait(false);
            }
          }}
        >
          <Signature />
          {busy
            ? "Comparing…"
            : report
              ? "Hide my matches"
              : "Find my matches on this page"}
        </button>
      </div>
      {err && <small role="alert">{err}</small>}
      {report && (
        <div className="caseEvidence stack small">
          <strong>Personal fit · {report.count} titles checked</strong>
          <small>
            Chart order stays the same.{" "}
            {report.themes.length
              ? "Recurring genres · " + report.themes.join(" · ")
              : "No repeated genres found."}
          </small>
          {report.matches.map((m) => (
            <div key={m.id}>
              <b>
                {m.taste.score}% · {m.title}
              </b>
              <small>{m.taste.matches.join(" · ")}</small>
            </div>
          ))}
          {!report.matches.length && (
            <p>
              No strong overlap on this page. Sparse metadata can hide a good
              match.
            </p>
          )}
        </div>
      )}
    </div>
  );
}
