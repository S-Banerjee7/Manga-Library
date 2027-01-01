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
