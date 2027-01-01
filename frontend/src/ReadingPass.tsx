import { useState } from "react";
import { type Entry, hasStarted, save, useData, useUI } from "./api";

type Pass = {
  uid:string; current_label:string; start_label:string; original_target:string;
  target:string; full_pass:boolean; eligible:boolean; phase:string; open_slot?:number;
};
type Lifetime = {
  activity:Record<"ordinary"|"legacy"|"reread"|"total",number>;
  sessions:{phase:string;amount:number}[];
};

export function LifetimeActivity(){
  const {data}=useData<Lifetime>("reading");
  if(!data)return null;
  const a=data.activity;
  return <section className="panel stack">
    <h2>All-time reading activity</h2>
    <strong>{a.total} chapters recorded</strong>
    <span>Ordinary {a.ordinary} · Rereads {a.reread} · Earlier activity {a.legacy}</span>
    <small>Rereads are included once. Earlier records have no reliable session or original time zone. Counts measure forward movement, including repeated chapters.</small>
    <span>{data.sessions.find(s=>s.phase==="full")?.amount||0} confirmed full passes · {data.sessions.find(s=>s.phase==="partial")?.amount||0} partial passes</span>
  </section>;
}

export function ReadingPass({entry:e,pending}:{entry:Entry;pending:boolean}){
  const {data,isError,refetch}=useData<Pass[]>("reading/"+e.id,9000);
  const saving=useUI(s=>s.saving);
  const [label,setLabel]=useState(""),[target,setTarget]=useState("");
  const [start,setStart]=useState("0"),[full,setFull]=useState(false),[fix,setFix]=useState("");
  const pass=data?.find(s=>s.open_slot===1);
  const paused=pass?.phase==="paused";
  const dropped=e.status==="Dropped";
  const busy=pending||saving||dropped||!data||isError;
  async function apply(action:string,question?:string){
    if(busy || (question && !window.confirm(question)))return;
    if(await save("reading/"+e.id,{revision:e.revision,action,uid:pass?.uid,
        label:action==="start"?start:label,target,full,confirm:!!question,requestId:crypto.randomUUID()},
        "POST","Reread updated")){
      setLabel("");setTarget("");setFull(false);setStart("0");
    }else await refetch();
  }
  return <section className="panel stack">
    <h2>Reading progress</h2>
    <span>Ordinary · {e.chapter||"Unread"}{e.highest_position&&" · Highest recorded "+e.highest_position}</span>
    {isError && <button onClick={()=>refetch()}>Retry loading rereads</button>}
    {dropped && <small>Change Dropped to resume progress. A paused reread stays paused until you resume it.</small>}
    <details>
      <summary>Fix a mistake</summary>
      <form className="stack" onSubmit={async ev=>{
        ev.preventDefault();
        if(fix.trim() && await save("progress",[{id:e.id,revision:e.revision,action:"correct",label:fix}],"POST","Position corrected"))setFix("");
      }}>
        <small>This moves your ordinary position without changing activity. To remove credit for the last reading update, use Undo first.</small>
        <label>Correct chapter<input maxLength={100} required value={fix} onChange={ev=>setFix(ev.target.value)}/></label>
        <button disabled={busy||!fix.trim()}>Correct position</button>
      </form>
    </details>
    {pass?<div className="stack">
      <strong>Reread · {pass.current_label} of {pass.target} {paused && " · Paused"}</strong>
      <small>Started at {pass.start_label} · {pass.full_pass?"Full pass":"Selected passage"} · Original endpoint {pass.original_target}</small>
      {!paused && <>
        <label>Reread chapter<input maxLength={100} value={label} onChange={ev=>setLabel(ev.target.value)}/></label>
        <div className="row wrap">
          <button className="primary" disabled={busy||!label.trim()} onClick={()=>apply("read")}>Save reread progress</button>
          <button disabled={busy} onClick={()=>apply("undo","Undo the last eligible reread update and its original activity?")}>Undo reread update</button>
          <button disabled={busy||!label.trim()} onClick={()=>apply("correct","Move only your reread position without changing activity?")}>Fix reread position</button>
        </div>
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
        <label>Starting position<input maxLength={100} value={start} onChange={ev=>setStart(ev.target.value)}/></label>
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
