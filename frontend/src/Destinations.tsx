import { useState } from "react";
import { save, useData, useUI } from "./api";

export type DestinationPanel = {
  edition:string; language:string; stamp:string; revision:number;
  selected:Record<string,string>;
  options:{key:string; name:string; labels:string[]}[];
  decisions:{label:string; url?:string|null; ask?:string|null; via:string}[];
};

export function SourceChoice({panel,id,label="",shared=false}:{
  panel?:DestinationPanel|null; id:number; label?:string; shared?:boolean
}){
  const saving=useUI(s=>s.saving);
  const [choice,choose]=useState<string>();
  if(!panel)return null;
  const selected=Object.hasOwn(panel.selected,label)?panel.selected[label]:"";
  const options=panel.options.filter(o=>!label||o.labels.includes(label));
  if(!selected&&!options.length)return null;
  const action=(key:string)=>save((shared?"admin/sources/":"library/")+id+"/destinations",{
    edition:panel.edition,language:panel.language,stamp:panel.stamp,revision:String(panel.revision),
    key,label,confirm:shared?"yes":""
  },"PUT",shared?"Default updated":"Source updated");
  const title=label?"Source for chapter "+label:"Source for this title";
  return <span className="row wrap" style={{maxWidth:"100%",minWidth:0,gap:6}}>
    <select aria-label={title} title={title} style={{width:"auto",maxWidth:label&&!shared?"9rem":"100%",minWidth:0,
        padding:"5px 8px",fontSize:"0.82rem"}} value={choice??selected} disabled={saving}
        onChange={e=>shared?choose(e.target.value):void action(e.target.value)}>
      <option value="">{label?"Source":"Title source"} · Auto</option>
      {selected&&!options.some(o=>o.key===selected)&&<option disabled value={selected}>Unavailable</option>}
      {options.map(o=><option key={o.key} value={o.key}>{o.name}{options.some(p=>p.name===o.name&&p.key!==o.key)?" · "+o.key:""}</option>)}
    </select>
    {shared&&choice!==undefined&&choice!==selected&&<>
      <button type="button" disabled={saving} onClick={async()=>{if(await action(choice))choose(undefined)}}>Apply for everyone</button>
      <button type="button" disabled={saving} onClick={()=>choose(undefined)}>Cancel</button>
    </>}
  </span>
}

export function SharedDestinations({id}:{id:number}){
  const {data,error}=useData<DestinationPanel|null>("admin/sources/"+id+"/destinations");
  const [label,select]=useState("");
  if(error)return <small>Source defaults unavailable.</small>;
  if(!data)return null;
  const labels=[...new Set([...Object.keys(data.selected),...data.options.flatMap(o=>o.labels)])].filter(Boolean);
  return <details>
    <summary>Reading defaults · {data.language.toUpperCase()}</summary>
    <div className="stack">
      <small>Personal choices take priority. Auto clears just this choice.</small>
      {!labels.length&&!data.options.length&&!data.selected[""]&&<small>No tested chapter links available.</small>}
      <SourceChoice key={data.stamp} panel={data} id={id} shared/>
      {!!labels.length&&<select aria-label="Chapter to override" value={label} onChange={e=>select(e.target.value)}>
        <option value="">Choose a chapter…</option>
        {labels.map(l=><option key={l} value={l}>{l}{Object.hasOwn(data.selected,l)?" · Custom":""}</option>)}
      </select>}
      {label&&<SourceChoice key={data.stamp+"/"+label} panel={data} id={id} label={label} shared/>}
    </div>
  </details>
}
