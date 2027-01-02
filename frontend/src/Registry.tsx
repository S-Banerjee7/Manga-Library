import { useState } from "react";
import { Link } from "react-router-dom";
import {LilyFeatures} from "./LilyFeatures";
import { client, save, request, useData } from "./api";
const path="admin/moriarty/registry";
type Route={provider:string;model:string;priority:number;specialty:string;approved:boolean;freeAccount:boolean;enabled:boolean;retired:boolean;ceiling:number;revision:number};
type Options={website:boolean;lily:boolean;professor:boolean;minutes:number;exchanges:number;intelligence:string;quota:string;revision:number};
type Report={days_ago:number;provider:string;model:string;channel:string;task:string;attempts:number;outcome:string;latency?:number;inputs?:number;outputs?:number};
type Data={checks?:{provider:string;model:string;capability:string;result:string;checked:string}[];options:Options;routes:Route[];keys:Record<string,boolean>;metrics:Report[];coverage:{editions:number;catalogue:number;destinations:number;conflicts:number}};
export function LilyMark({size=22}:{size?:number}){
  return <img className="lilyMark" src="/lily.svg" width={size} height={size} alt="" aria-hidden="true"/>
}
function Channel({initial,lily}:{initial:Options;lily:boolean}){
  const [o,set]=useState(initial);
  return <form className="stack" onSubmit={e=>{e.preventDefault();void save(path+"/options",o,"PUT")}}>
    {lily?<><label><input type="checkbox" checked={o.lily} onChange={()=>set({...o,lily:!o.lily})}/>Conversation in Lily</label>
    <label><input type="checkbox" checked={o.professor} onChange={()=>set({...o,professor:!o.professor})}/>Ask Moriarty in Telegram</label>
    <small>Library commands and alerts stay available when conversation is off.</small></>:
    <><label><input type="checkbox" checked={o.website} onChange={()=>set({...o,website:!o.website})}/>Website assistance</label>
    <label>Intelligence<select value={o.intelligence} onChange={e=>set({...o,intelligence:e.target.value})}>{["Maximum","Balanced","Economy"].map(x=><option key={x}>{x}</option>)}</select></label>
    <label>Quota mode<select value={o.quota} onChange={e=>set({...o,quota:e.target.value})}>{["Dynamic","Hybrid","Static"].map(x=><option key={x}>{x}</option>)}</select></label>
    <label>Recent exchanges<input type="number" min={1} max={40} required value={o.exchanges} onChange={e=>set({...o,exchanges:+e.target.value})}/></label>
    <label>Idle minutes<input type="number" min={5} max={720} required value={o.minutes} onChange={e=>set({...o,minutes:+e.target.value})}/></label></>}
    <button>Save {lily?"Lily":"routing"} settings</button>
  </form>
}
function Model({initial,data}:{initial:Route;data:Data}){
  const checks=data.checks?.filter(c=>c.provider===initial.provider&&c.model===initial.model)??[];
  const passed=checks.some(c=>c.capability==="Text"&&c.result==="Passed");
  const [r,set]=useState(initial),[result,report]=useState(""),[busy,wait]=useState(false);
  async function test(capability:string){
    wait(true);report("Testing…");
    try{report((await request<{result:string}>(path+"/test?capability="+capability,"POST",initial)).result);await client.invalidateQueries({queryKey:[path]})}
    catch(e){report((e as Error).message)}finally{wait(false)}
  }
  return <details className="caseEvidence"><summary>{initial.model} · {initial.retired?"Retired":initial.enabled?"Enabled":"Off"}</summary>
    <form className="stack" onSubmit={e=>{e.preventDefault();void save(path,r,"PUT")}}>
      <label>Best use<select value={r.specialty} onChange={e=>set({...r,specialty:e.target.value})}>{["Fast","Reasoning","Taste","General"].map(t=><option key={t}>{t}</option>)}</select></label>
      <label>Priority<input type="number" min={0} max={100} required value={r.priority} onChange={e=>set({...r,priority:+e.target.value})}/></label>
      <label>Daily ceiling · 0 inherits<input type="number" min={0} max={1000000} required value={r.ceiling} onChange={e=>set({...r,ceiling:+e.target.value})}/></label>
      <label><input type="checkbox" checked={r.approved} onChange={()=>set({...r,approved:!r.approved,enabled:false})}/>Zero retention and no training verified</label>
      <label><input type="checkbox" checked={!!r.freeAccount} onChange={()=>set({...r,freeAccount:!r.freeAccount,enabled:false})}/>Free account access with no overages verified</label>
      <label><input type="checkbox" checked={r.enabled} disabled={!r.enabled&&(!r.approved||!r.freeAccount||r.retired||!passed)} onChange={()=>set({...r,enabled:!r.enabled})}/>Enabled</label>
      <label><input type="checkbox" checked={r.retired} onChange={()=>set({...r,retired:!r.retired,enabled:false,approved:false})}/>Retire</label>
      <button>Save route</button>
      <small>{initial.retired?"Retired":!data.keys[initial.provider]?"Key unavailable":!initial.approved||!initial.freeAccount?"Review required":!passed?"Text test required":initial.enabled?"Enabled · subject to provider limits":"Test passed · off"}</small>
      {["Text","Vision","Structured","Tools"].map(k=>{
        const check=checks.find(c=>c.capability===k);
        return <div className="row between wrap" key={k}>
          <button type="button" disabled={busy||!initial.approved||!initial.freeAccount||initial.retired||!data.keys[initial.provider]} onClick={()=>void test(k)}>Test {k.toLowerCase()}</button>
          <small>{check?check.result+" · "+new Date(check.checked).toLocaleString():"Untested"}</small>
        </div>})}
      <small role="status">{result}</small>
    </form></details>
}
function Provider({name,data}:{name:string;data:Data}){
  const [ids,list]=useState<string[]>([]),[message,tell]=useState("");
  async function discover(){
    tell("Checking catalogue…");
    try{const r=await request<{models:string[]}>(path+"/discover?provider="+name,"POST",{});list(r.models);tell(r.models.length+" compatible IDs returned. Review availability and terms before enabling.")}
    catch(e){tell((e as Error).message)}
  }
  return <details><summary>{name} · {data.keys[name]?"Key detected":"Check credentials"}</summary>
    <div className="stack">
      <button disabled={!data.keys[name]} onClick={discover}>Refresh catalogue</button><small role="status">{message}</small>
      <form className="row wrap" onSubmit={e=>{e.preventDefault();void save(path,{provider:name,model:new FormData(e.currentTarget).get("model"),priority:50,specialty:"General",ceiling:0,enabled:false,approved:false,retired:false,revision:-1},"PUT")}}>
        <input name="model" list={name} aria-label="Model ID" placeholder="Exact model ID" required maxLength={140}/><datalist id={name}>{ids.map(id=><option key={id}>{id}</option>)}</datalist><button>Add disabled</button>
      </form>
      {data.routes.filter(r=>r.provider===name).map(r=><Model key={r.model+r.revision} initial={r} data={data}/>)}
    </div>
  </details>
}
function Activity({rows,refresh}:{rows:Report[];refresh:()=>void}){
  const [range,select]=useState(1);
  const calls=rows.filter(m=>m.days_ago<range);
  const sum=(list:Report[])=>list.reduce((total,m)=>total+m.attempts,0);
  const attempts=sum(calls),success=sum(calls.filter(m=>m.outcome==="Success"));
  const pending=sum(calls.filter(m=>m.outcome==="Running"));
  const days=Array.from({length:range},(_,i)=>{
    const age=range-1-i, day=calls.filter(m=>m.days_ago===age);
    return {age,total:sum(day),passed:sum(day.filter(m=>m.outcome==="Success"))};
  });
  const maximum=Math.max(1,...days.map(d=>d.total));
  return <details className="modelActivity">
    <summary>Inference attempts · {success} of {attempts} successful</summary>
    <div className="row wrap">
      <label>Period<select value={range} onChange={e=>select(+e.target.value)}>
        <option value={1}>Today</option><option value={7}>Last 7 days</option>
      </select></label>
      <button onClick={refresh}>Refresh diagnostics</button>
    </div>
    <p>UTC · {pending} running · {attempts-success-pending} unsuccessful. Retries count separately.</p>
    {range>1&&days.map(d=><div className="modelDay" key={d.age}>
      <span>{d.age?d.age+"d ago":"Today"}</span>
      <span className="modelTrack" aria-hidden="true"><i style={{width:(100*d.total/maximum)+"%"}}>
        <i style={{width:(100*d.passed/(d.total||1))+"%"}}/></i></span>
      <span aria-label={d.passed+" successful out of "+d.total}>{d.passed} / {d.total}</span>
    </div>)}
    {attempts===0&&<p>No calls recorded for this period.</p>}
    {calls.map((m,i)=><p key={i}><b>{m.channel} · {m.task} · {m.outcome}</b><br/>
      {m.provider} · {m.model}<br/>{m.days_ago?m.days_ago+"d ago":"Today"} · {m.attempts} attempts · {m.latency??"—"} ms average · {m.inputs??"—"} in / {m.outputs??"—"} out</p>)}
  </details>
}
export function Registry({lily=false}:{lily?:boolean}){
  const {data,error,refetch}=useData<Data>(path);
  if(!data)return <p>{error?.message||"Checking routes…"}</p>
  const c=data.coverage;
  const calls=data.metrics.filter(m=>!lily||m.channel==="Telegram");
  return <section className="panel stack intelligenceAdmin">
    <h2 className="row">{lily?<><LilyMark size={44}/> Lily</>:"Providers & models"}</h2>
    <Channel key={data.options.revision} initial={data.options} lily={lily}/>
    {lily?<><LilyFeatures/><Link to="/admin?tab=moriarty">Shared models and allowances →</Link></>:<>
      <small>Save the account review, then test before activation. Tests use a public sample and count towards limits.</small>
      {Object.keys(data.keys).map(name=><Provider key={name} name={name} data={data}/>)}
      <h3>Saved chapter evidence</h3><p>{c.editions} editions with evidence across {c.catalogue} catalogue records · {c.destinations} distinct destinations · {c.conflicts} disputed labels</p></>}
    <Activity rows={calls} refresh={()=>void refetch()}/>
  </section>
}
