import { useLayoutEffect, useState } from "react";
import { Check, ChevronUp } from "lucide-react";
import { client, notify, request, useData } from "./api";

const palette = [
  ["violet","Violet","#a273ff"],["ocean","Ocean","#6999ff"],["mint","Mint","#45d4b1"],
  ["rose","Rose","#fb78a1"],["amber","Amber","#f2b657"],["sky","Sky","#52c9f5"]
];
const key="account/appearance";
type Choice={accent:string};

export function useAccent(){
  const {data}=useData<Choice>(key,60000);
  useLayoutEffect(()=>{
    const root=document.documentElement;
    root.dataset.accent=data?.accent||"violet";
    return ()=>{delete root.dataset.accent};
  },[data?.accent]);
}
export function AccentPicker(){
  const {data,isError,refetch}=useData<Choice>(key);
  const [busy,setBusy]=useState(false);
  async function apply(accent:string){
    if(busy||!data||data.accent===accent)return;
    setBusy(true);
    await client.cancelQueries({queryKey:[key]});
    client.setQueryData([key],{accent});
    try{await request(key,"POST",{accent})}
    catch{client.setQueryData([key],data);notify("Couldn’t save your colour. Try again.")}
    finally{setBusy(false)}
  }
  return <div className="colourPicker" role="group" aria-label="Accent colour">
    <div>Accent colour <small>· {palette.find(([id])=>id===data?.accent)?.[1]}</small></div>
    <div className="row wrap">{palette.map(([id,label,color])=>
      <button key={id} type="button" title={label} aria-label={label} aria-pressed={data?.accent===id}
        disabled={busy||!data} onClick={()=>apply(id)}>
        <span style={{background:color}}>{data?.accent===id&&<Check size={17}/>}</span>
      </button>)}</div>
    {isError?<button onClick={()=>refetch()}>Retry colours</button>:<small>Saved to your account · Violet is the default</small>}
  </div>
}

const labels:Record<string,string>={mu:"MangaUpdates · Weekly",mb:"MangaBaka · Rising",kitsu:"Kitsu · Most followed"};
type Config={sources:string[];available:string[]};
const path="discover/chart-sources";
export function ChartSettings(){
  const [open,expand]=useState(false);
  const [busy,setBusy]=useState(false);
  const {data,isError,refetch}=useData<Config>(path,undefined,open);
  async function update(sources:string[]){
    if(!data||busy)return;
    setBusy(true);
    try{
      const next=await request<Config>(path,"POST",{sources,previous:data.sources});
      client.setQueryData([path],next);
      await client.invalidateQueries({predicate:q=>String(q.queryKey[0]).startsWith("discover/trending?")});
      notify("Global sources updated");
    }catch(e){notify((e as Error).message);void refetch()}
    finally{setBusy(false)}
  }
  return <details className="panel charts" onToggle={e=>{if(e.target===e.currentTarget)expand(e.currentTarget.open)}}>
    <summary>Global trending sources</summary>
    <details><summary>What if a chart goes offline?</summary>
      <p>Turn off the unavailable chart and move another to First. Local trends still work. Enable a returning chart to test it again. A new chart service needs a reviewed integration.</p>
    </details>
    <p>For all readers on the website and Telegram. The first source leads when combined. New sources must pass a live test.</p>
    {isError?<button onClick={()=>refetch()}>Retry sources</button>:!data?<small>Loading…</small>:
      [...data.sources,...Object.keys(labels).filter(id=>!data.sources.includes(id))].map(id=>{
        const active=data.sources.includes(id);
        return <div className="row between wrap" key={id}>
          <label className="row"><input type="checkbox" checked={active} disabled={busy||(!active&&!data.available.includes(id))}
            onChange={()=>update(active?data.sources.filter(s=>s!==id):[...data.sources,id])}/>
            {labels[id]}{!data.available.includes(id)&&" (offline)"}</label>
          {data.sources.indexOf(id)>0&&<button disabled={busy} onClick={()=>update([id,...data.sources.filter(s=>s!==id)])}><ChevronUp size={16}/>First</button>}
        </div>
      })}
    {data&&!data.sources.length&&<small>Global charts are off. Local is still available.</small>}
  </details>
}

export function CatalogueSettings(){
  const path="admin/catalogue-options";
  const [open,expand]=useState(false),[busy,setBusy]=useState(false);
  const {data,isError,refetch}=useData<{combine:boolean;kitsu:boolean}>(path,undefined,open);
  async function change(field:"combine"|"kitsu"){
    if(!data||busy)return;
    setBusy(true);
    try{
      const result=await request(path,"POST",{...data,[field]:!data[field]});
      client.setQueryData([path],result);
      await client.invalidateQueries({queryKey:["discover/chart-sources"]});
      notify("Catalogue sources updated");
    }catch(e){notify((e as Error).message);void refetch()}
    finally{setBusy(false)}
  }
  return <details className="panel charts" onToggle={e=>{if(e.target===e.currentTarget)expand(e.currentTarget.open)}}>
    <summary>Catalogue sources</summary>
    <details><summary>Adding or repairing a source</summary>
      <p>Use Source Manager for supported series links. If a catalogue moves, keep saved editions and verify the new address before changing any links. A new catalogue API needs an integration and a sample search test.</p>
    </details>
    <p>Saved editions stay available during provider outages. MangaUpdates can fill gaps if MangaBaka fails.</p>
    {isError?<button onClick={()=>refetch()}>Retry</button>:data&&<>
      <label className="row"><input type="checkbox" checked={data.combine} disabled={busy} onChange={()=>change("combine")}/>Combine MangaUpdates and MangaBaka in manual search</label>
      <label className="row"><input type="checkbox" checked={data.kitsu} disabled={busy} onChange={()=>change("kitsu")}/>Test and add Kitsu to catalogue search</label>
      <small>{busy?"Checking source…":"Enabled sites receive search terms. Hosting restrictions still apply."}</small>
    </>}
  </details>
}
