import { useState } from "react";
import { type CreditImpact, type Entry, hasStarted, save, useData, useUI } from "./api";

type Pass = {
  uid:string; current_label:string; start_label:string; original_target:string;
  target:string; full_pass:boolean; eligible:boolean; phase:string; open_slot?:number;
};
type Lifetime = {
  activity:Record<"ordinary"|"legacy"|"reread"|"total"|"verified"|"reported",number>;
  datedDays:number;longest:number;
  sessions:{phase:string;amount:number}[];
};

export function LifetimeActivity(){
  const {data,isError,refetch}=useData<Lifetime>("reading");
  if(isError)return <button onClick={()=>refetch()}>Retry reading activity</button>;
  if(!data)return <div className="skeleton"/>;
  const a=data.activity;
  const parts=[
    {name:"Ordinary",amount:a.ordinary,color:"#55cfbc"},
    {name:"Rereads",amount:a.reread,color:"#ac93ed"},
    {name:"Earlier activity",amount:a.legacy,color:"#e4b464"},
  ];
  const number=(n:number)=>n.toLocaleString(undefined,{maximumFractionDigits:12});
  return <section className="panel stack" aria-label="Reading activity totals">
    <h2>All-time reading activity</h2>
    {a.total>0?<><strong style={{fontSize:"clamp(1.6rem,4vw,2.5rem)",overflowWrap:"anywhere"}}>{number(a.total)} chapters recorded</strong>
      <div aria-hidden="true" style={{display:"flex",height:10,borderRadius:10,overflow:"hidden"}}>
        {parts.map(p=><span key={p.name} style={{width:(100*p.amount/a.total)+"%",background:p.color}}/>)}
      </div>
      <div className="row wrap">{parts.map(p=><span key={p.name} style={{borderInlineStart:"3px solid "+p.color,paddingInlineStart:8}}>
        {p.name} <b>{number(p.amount)}</b></span>)}</div>
      {a.verified+a.reported>0&&<small>Verified chapters {number(a.verified)} · Reader-reported {number(a.reported)}</small>}
      {data.datedDays>0&&<span>{data.datedDays} active days with recorded dates · Longest streak {data.longest} days</span>}
    </>:<p>No credited reading yet. Saved positions stay separate.</p>}
    {data.sessions.length>0&&<span>{data.sessions.find(s=>s.phase==="full")?.amount||0} confirmed full passes · {data.sessions.find(s=>s.phase==="partial")?.amount||0} partial passes</span>}
    {a.legacy>0&&<details><summary>About earlier activity</summary>
      <small>These records lack their original reporting date or time zone. They count toward the total and stay outside dated streaks.</small>
    </details>}
  </section>;
}

export function HistoryVisibility({global=false}:{global?:boolean}){
  const data=useData<{preference:string;defaultVisible:boolean}>("history/preferences");
  const busy=useUI(s=>s.saving);
  if(!data.data)return data.isError?<button onClick={()=>data.refetch()}>Retry history preferences</button>:null;
  const fallback=data.data.defaultVisible?"show":"hide";
  return <label>{global?"Undo history · site default":"Show undo actions in reading history"}
    <select disabled={busy} value={global?fallback:data.data.preference}
      onChange={ev=>void save(global?"admin/history/default":"history/preferences",{preference:ev.target.value},"PUT")}>
      {!global&&<option value="inherit">Use site default ({fallback})</option>}
      <option value="hide">Hide</option>
      <option value="show">Show</option>
    </select>
  </label>
}

export function ReadingPass({entry:e,pending}:{entry:Entry;pending:boolean}){
  const {data,isError,refetch}=useData<Pass[]>("reading/"+e.id,9000);
  const saving=useUI(s=>s.saving);
  const [boundary,setBoundary]=useState(e.reading_start||"");
  const [label,setLabel]=useState(""),[target,setTarget]=useState("");
  const [start,setStart]=useState("0"),[full,setFull]=useState(false),[fix,setFix]=useState("");
  const [question,ask]=useState<{key:string;text:string}&CreditImpact>();
  const [remaining,setRemaining]=useState(""),[count,setCount]=useState("");
  const [undoAt,setUndoAt]=useState<string>();
  const scope=e.id+"@"+e.revision;
  const ordinary=scope+"/fix/"+fix;
  const pass=data?.find(s=>s.open_slot===1);
  const reread=scope+"/"+pass?.uid+"/"+label;
  const [choice,choose]=useState("");
  const clarify=(key:string)=>(text:string,impact:CreditImpact)=>{
    setRemaining("");choose("");ask({key,text,...impact});
  };
  const reduceKey=(session?:string)=>scope+"/reduce/"+(session||"ordinary");
  const reducing=question?.key===reduceKey()||question?.key===reduceKey(pass?.uid);
  const selected=question?.reports.find(r=>r.id===choice);
  const multiple=(question?.reports.length??0)>1;
  const validCount=(!multiple||!!selected)&&/^\d+$/.test(remaining)
    &&Number(remaining)<=(selected?.maximum??question?.reports[0]?.maximum??0)-(reducing?1:0);
  const index=multiple?question?.reports.findIndex(r=>r.id===choice)??-1:0;
  const changes=question&&validCount?[...question.fixed,...question.reports.map((r,i)=>({
    ...r,before:r.maximum,after:i===index?Number(remaining):!reducing&&i<index?0:r.maximum
  }))]:[];
  const projected=question?changes.reduce((n,r)=>n-r.before+r.after,question.total):0;
  const days=new Map<string,number>();
  for(const r of changes)if(r.day&&r.before!==r.after)days.set(r.day,(days.get(r.day)??0)+r.before-r.after);
  const field=(key:string)=>question?.key===key&&<div className="stack" aria-live="polite">
    {multiple&&<>
      <label>Reading report
        <select required value={choice} style={{width:"100%",minWidth:0,maxWidth:"100%"}}
          onChange={ev=>{choose(ev.target.value);setRemaining("")}}>
          <option value="">Choose a report</option>
          {question.reports.map((r,i)=><option key={r.id} value={r.id}>
            {i+1}. {r.day||"Earlier"} · {r.end} · {r.original??"?"} original · {r.maximum} active
          </option>)}
        </select>
      </label>
      <small>Earlier reports stay unchanged. Unsure which report? Check your history before saving.</small>
    </>}
    {!multiple&&question.reports.map(r=><small key={r.id}>{r.day||"Earlier"} · {r.end} · {r.original??"?"} original · {r.maximum} active</small>)}
    {(!multiple||selected)&&<label>{reducing?"Chapters remaining in this report":multiple?"Chapters remaining in this report (0–"+selected?.maximum+")":question.text}
      <input type="number" min="0" max={(selected?.maximum??question.reports[0]?.maximum??0)-(reducing?1:0)} step="1" required
        inputMode="numeric" value={remaining} onChange={ev=>setRemaining(ev.target.value)}/>
    </label>}
    {validCount&&<section className="stack" aria-label="Correction preview">
      <strong>Pass credit · {question.total} → {Number(projected.toFixed(12))}</strong>
      <span>Lifetime · {question.lifetime} → {Number((question.lifetime-question.total+projected).toFixed(12))}</span>
      {reducing?<span>Position and coverage stay unchanged.</span>:
        <span>{key===ordinary?e.chapter:pass?.current_label} → {key===ordinary?fix:label}</span>}
      <div style={{maxHeight:"14rem",overflowY:"auto",overflowWrap:"anywhere"}}>
        {Array.from(days,([day,loss])=><p key={day}>{day} total · {question.daily[day]} → {Number((question.daily[day]-loss).toFixed(12))}
          {question.daily[day]===loss&&" · Removes this active day"}</p>)}
        {changes.map((r,i)=><p key={i}>{r.day||"Earlier"} · {r.end}<br/>
          <small>{r.original??"?"} original · {r.before} → {r.after} active</small></p>)}
      </div>
      <small>Other reports stay unchanged.</small>
    </section>}
  </div>;
  const paused=pass?.phase==="paused";
  const dropped=e.status==="Dropped";
  const busy=pending||saving||dropped||!data||isError;
  const needsRemaining=question?.key===reread;
  const countControl=(session?:string)=>{
    const key=reduceKey(session);
    const open=question?.key===key;
    async function adjustCount(){
      if(busy||(open&&!validCount))return;
      const reportId=open?(selected??question?.reports[0])?.id:undefined;
      const request={revision:e.revision,action:"reduce",reportId};
      if(await save(session?"reading/"+e.id:"progress",session?
        {...request,uid:session,target:open?remaining:undefined,requestId:crypto.randomUUID()}:
        [{...request,id:e.id,amount:open?Number(remaining):undefined}],
        "POST","Report corrected",clarify(key))){
        ask(undefined);
        if(!session)setUndoAt(e.id+"@"+(Number(e.revision)+1));
      }
    }
    return <div className="stack">
      {open&&field(key)}
      <div className="row wrap">
        <button type="button" disabled={busy||(open&&!validCount)} onClick={adjustCount}>
          {open?"Save lower count":session?"Fix a reread count":"Fix a reported count"}</button>
        {open&&<button type="button" onClick={()=>ask(undefined)}>Cancel</button>}
      </div>
    </div>;
  };
  async function apply(action:string,question?:string){
    if(busy || (question && !window.confirm(question)))return;
    const retaining=action==="correct"&&needsRemaining;
    const reporting=action==="read"&&count!=="";
    if(await save("reading/"+e.id,{revision:e.revision,action:retaining?"retain":reporting?"report":action,uid:pass?.uid,
        reportId:retaining?selected?.id:undefined,label:action==="start"?start:label,target:retaining?remaining:reporting?count:target,full,confirm:!!question,requestId:crypto.randomUUID()},
        "POST","Reread updated",clarify(reread))){
      ask(undefined);setCount("");
      setLabel("");setTarget("");setFull(false);setStart("0");
    }else await refetch();
  }
  return <section className="panel stack">
    <h2>Reading progress</h2>
    <span>Ordinary · {e.chapter||"Unread"}{e.highest_position&&" · Highest recorded "+e.highest_position}</span>
    {!hasStarted(e)&&!dropped?<details>
      <summary>Start reading from chapter</summary>
      <label>First chapter (optional)<input maxLength={100} value={boundary} placeholder="Earliest known chapter" onChange={ev=>setBoundary(ev.target.value)}/></label>
      <button disabled={busy} onClick={()=>save("progress",[{id:e.id,revision:e.revision,action:"boundary",label:boundary}])}>Save starting chapter</button>
    </details>:e.reading_start&&<small>Started from {e.reading_start}</small>}
    {isError && <button onClick={()=>refetch()}>Retry loading rereads</button>}
    {dropped && <small>Change Dropped to resume progress. A paused reread stays paused until you resume it.</small>}
    <details>
      <summary>Log reading today</summary>
      <form className="stack" onSubmit={async ev=>{
        ev.preventDefault();
        const form=ev.currentTarget, values=new FormData(form);
        if(await save("progress",[{id:e.id,revision:e.revision,action:"report",
          label:values.get("end"),amount:Number(values.get("count"))}],"POST","Reading recorded"))form.reset();
      }}>
        <label>Last chapter read<input name="end" required maxLength={100} placeholder="158"/></label>
        <label>Chapters read today<input name="count" type="number" inputMode="numeric" min="1" step="1" required placeholder="58"/></label>
        <small>Count only new reading through this chapter. Without a chapter list, this is reader-reported.</small>
        <button disabled={busy}>Record reading</button>
      </form>
    </details>
    <details>
      <summary>Fix a mistake</summary>
      <form className="stack" onSubmit={async ev=>{
        ev.preventDefault();
        if(fix.trim() && fix.trim()!==e.chapter && await save("progress",[{id:e.id,revision:e.revision,action:"correct",label:fix,
          reportId:question?.key===ordinary?selected?.id:undefined,amount:question?.key===ordinary?Number(remaining):undefined}],"POST","Position corrected",clarify(ordinary))){
          setFix("");ask(undefined);setUndoAt(e.id+"@"+(Number(e.revision)+1));
        }
      }}>
        <small>Moving back reverses later credit. Moving ahead here adds no activity.</small>
        <label>Correct chapter<input maxLength={100} required value={fix} onChange={ev=>{ask(undefined);setFix(ev.target.value)}}/></label>
        {field(ordinary)}
        <button disabled={busy||!fix.trim()||fix.trim()===e.chapter||(question?.key===ordinary&&!validCount)}>Correct position</button>
        {undoAt===scope&&<button type="button" disabled={busy} onClick={()=>save("progress",[{id:e.id,revision:e.revision,action:"undo"}],"POST","Correction undone")}>Undo correction</button>}
      </form>
      {countControl()}
    </details>
    {pass?<div className="stack">
      <strong>Reread · {pass.current_label} of {pass.target} {paused && " · Paused"}</strong>
      <small>Started at {pass.start_label} · {pass.full_pass?"Full pass":"Selected passage"} · Original endpoint {pass.original_target}</small>
      {!paused && <>
        <label>Reread chapter<input maxLength={100} value={label} onChange={ev=>{ask(undefined);setLabel(ev.target.value)}}/></label>
        {field(reread)}
        {!needsRemaining&&<details><summary>Report a reread count</summary>
          <label>Chapters read today<input type="number" min="1" step="1" inputMode="numeric" value={count} onChange={ev=>setCount(ev.target.value)}/></label>
        </details>}
        <div className="row wrap">
          <button className="primary" disabled={busy||!label.trim()||needsRemaining} onClick={()=>apply("read")}>Save reread progress</button>
          <button disabled={busy} onClick={()=>apply("undo")}>Undo reread update</button>
          <button disabled={busy||!label.trim()||(needsRemaining&&!validCount)} onClick={()=>apply("correct")}>Fix reread position</button>
        </div>
        {countControl(pass.uid)}
        <details><summary>Extend the endpoint</summary>
          <label>Later chapter<input maxLength={100} value={target} onChange={ev=>setTarget(ev.target.value)}/></label>
          <button disabled={busy||!target.trim()} onClick={()=>apply("extend")}>Extend this pass</button>
        </details>
      </>}
      <div className="row wrap">
        <button disabled={busy} onClick={()=>apply(paused?"resume":"pause")}>{paused?"Resume reread":"Pause reread"}</button>
        {!!pass.full_pass&&!!pass.eligible&&!paused&&<button disabled={busy} onClick={()=>apply("full","Confirm you reread this edition from the beginning through "+pass.target+"? This completes this pass only.")}>Confirm full reread</button>}
        <button disabled={busy} onClick={()=>apply("partial","Close as a partial reread?")}>Finish partial pass</button>
        <button disabled={busy} onClick={()=>apply("abandon","Abandon this reread? Recorded activity stays in history.")}>Abandon</button>
      </div>
    </div>:!hasStarted(e)?<small>Save progress before starting a reread.</small>:<details>
      <summary>Start a separate reread</summary>
      <div className="stack">
        <small>Keep your ordinary chapter and alert threshold. This is optional, even with Rereading status.</small>
        <label>Start rereading from chapter<input maxLength={100} value={start} onChange={ev=>setStart(ev.target.value)}/></label>
        <label>Read through chapter<input maxLength={100} value={target} onChange={ev=>setTarget(ev.target.value)}/></label>
        <label className="row"><input type="checkbox" checked={full} onChange={ev=>setFull(ev.target.checked)}/>Full pass from the beginning</label>
        <small>Use 0 before chapter one or the actual opening label. The endpoint stays fixed when new chapters arrive.</small>
        <button disabled={busy||!start.trim()||!target.trim()} onClick={()=>apply("start",full?"Confirm this edition begins here and its current endpoint is "+target+"?":undefined)}>Start reread</button>
      </div>
    </details>}
    {data?.some(s=>!s.open_slot)&&<details><summary>Previous passes</summary>
      {data.filter(s=>!s.open_slot).map(s=><p key={s.uid}>{s.start_label} → {s.current_label} · Target {s.target} · {s.phase}</p>)}
    </details>}
  </section>;
}
