import {useState} from "react";
import {save,useData} from "./api";
const url="admin/lily/features";
type Feature={capability:string;formats:string;enabled:boolean;passed:boolean;available:boolean;models:string[];revision:number;outcome?:string;tested?:string};
type Event={capability:string;outcome:string;created:string};
const labels:Record<string,string>={Vision:"Image understanding",Documents:"Document analysis",PDF:"PDF processing",OCR:"Text extraction · OCR"};
export function LilyFeatures(){
  const {data,error,refetch}=useData<{features:Feature[];events:Event[]}>(url);
  const [working,set]=useState("");
  async function change(f:Feature,action:string){
    if(action!=="Test"&&!confirm(action+" "+labels[f.capability]+"?"))return;
    set(f.capability);
    try{await save(url,{action,capability:f.capability,revision:f.revision,confirmed:true},"POST",action==="Test"?"Check finished":"Saved")}
    finally{set("")}
  }
  return <section className="lilyTools">
    <DailyReports/>
    <div className="row between wrap"><h3>File readers</h3><button onClick={()=>void refetch()}>Refresh</button></div>
    {!data?<small>{error?.message||"Checking availability…"}</small>:<>
      <div className="fileReaders">{data.features.map(f=><article key={f.capability}>
        <header><strong>{labels[f.capability]}</strong>
          <button type="button" role="switch" aria-checked={!!f.enabled} aria-label={labels[f.capability]}
            disabled={!!working||(!f.enabled&&(!f.passed||!f.available))}
            onClick={()=>void change(f,f.enabled?"Disable":"Enable")}>{f.enabled?"On":"Off"}</button></header>
        <small>{f.formats}</small>
        <small>{f.available?(f.capability==="Vision"?"Image route ready":"Local reader ready"):"Unavailable"} · {f.outcome||"Untested"}</small>
        {f.tested&&<small>Checked {new Date(f.tested).toLocaleString()}</small>}
        {f.capability!=="OCR"&&<details><summary>{f.models.length} tested {f.capability==="Vision"?"image":"text"} routes</summary>
          {f.models.length?f.models.map(m=><small key={m}>{m}</small>):<small>Model analysis unavailable</small>}</details>}
        <button disabled={!!working} onClick={()=>void change(f,"Test")}>{working===f.capability?"Checking…":"Check configuration"}</button>
      </article>)}</div>
      <details><summary>File activity</summary>{data.events.length?data.events.map((e,i)=><p key={i}>{e.capability} · {e.outcome} · {new Date(e.created).toLocaleString()}</p>):<small>No changes yet</small>}</details>
    </>}
  </section>
}

type HealthDay={day:string;created:string;connected:number;paused:number;faults:number;queued:number;uncertain:number;fileErrors:number};
type Reports={enabled:boolean;hour:number;revision:number;zone:string;days:HealthDay[]};
function DailyReports(){
  const path="admin/lily/reports";
  const {data,error,refetch}=useData<Reports>(path);
  const [busy,setBusy]=useState(false);
  if(!data)return <small>{error?.message||"Checking reports…"}</small>
  return <section className="stack">
    <div className="row between wrap"><h3>Daily health report</h3><button onClick={()=>void refetch()}>Refresh</button></div>
    <small>Saved here after the selected hour in {data.zone}. No messages are sent.</small>
    <form key={data.revision} className="row wrap" onSubmit={async e=>{
      e.preventDefault();
      const fields=new FormData(e.currentTarget);
      if(!confirm("Save the daily report schedule?"))return;
      setBusy(true);
      try{await save(path,{enabled:fields.has("enabled"),hour:Number(fields.get("hour")),revision:data.revision,confirmed:true},"POST","Schedule saved");await refetch()}
      finally{setBusy(false)}
    }}>
      <label className="row"><input type="checkbox" name="enabled" defaultChecked={data.enabled}/> Daily</label>
      <select aria-label="Report time" name="hour" defaultValue={data.hour}>
        {Array.from({length:24},(_,h)=><option key={h} value={h}>{String(h).padStart(2,"0")}:00</option>)}
      </select>
      <button disabled={busy}>Save schedule</button>
    </form>
    {!data.days.length?<small>No reports yet</small>:data.days.map((d,i)=><details key={d.day} open={i===0}>
      <summary>{d.day} · {d.faults} chat errors · {d.queued} queued</summary>
      <p>{d.connected} linked · {d.paused} paused · {d.uncertain} uncertain deliveries</p>
      <small>{d.fileErrors} file issues in 24 hours · {d.created} UTC</small>
    </details>)}
  </section>
}
