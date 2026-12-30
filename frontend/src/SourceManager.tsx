import {Explain} from "./Moriarty";
import {useState} from "react";
import {notify,request,useData} from "./api";

const initial={
  key:"",method:"link",edition:"",format:"manga",language:"en",remote:"",
  endpoint:"",chapter:"",rows:"",label:"",title:"",synopsis:"",identity:"",permission:"",
  pages:1,hours:12,priority:50,bearer:false,
};
type Config=typeof initial;
type Revision={
  source_key:string; revision:number; id:number; live_id?:number; config_json:string;
  state:string; title?:string; problem?:string; checked?:string; tested?:string; affected:number;
};
type Sample={label:string; title?:string; readerUrl?:string};
type Edition={id:number;title:string;format:string;edition_uid:string;authors?:string;publication?:string};
type Suggestion={editions:Edition[];remote?:string;key?:string;capability?:string;online?:boolean;adapter?:boolean;language?:string;duplicates?:string[]};
const presets:Record<string,string[]>={
  series:["","",""],json:["releases","chapter","title"],xml:["release","chapter","title"],
  rss:["item","title","title"],atom:["entry","title","title"],html:[".release",".chapter",".title"],link:["","",""],
};
export function SourceManager(){
  const [pages,setPages]=useState([0]);
  const registry=useData<Revision[]>("admin/sources?before="+pages[pages.length-1]);
  const [item,setItem]=useState<Revision>(),[config,set]=useState(()=>{
    const params=new URLSearchParams(location.search);
    const edition=params.get("edition")||"",format=params.get("format")||"";
    return /^[0-9a-f-]{36}$/.test(edition)&&["manga","manhwa","manhua","novel"].includes(format)
      ?{...initial,edition,format}:initial;
  });
  const [data,sample]=useState(""),[results,show]=useState<Sample[]>([]);
  const [synopsis,describe]=useState("");
  const [busy,working]=useState(false),[reviewed,review]=useState(false);
  const manual=config.method==="link",native=config.method==="series";
  const [term,search]=useState(""),[suggestion,suggest]=useState<Suggestion>(),[selected,pick]=useState<Edition>();
  async function lookup(){
    working(true);
    try{
      const result=await request<Suggestion>("admin/sources","POST",{action:"suggest",key:"",revision:0,version:0,reviewed:false,data:term,config});
      suggest(result);
      if(result.key)edit({key:result.key,remote:result.remote||"series",language:result.language||"en",
        method:result.online?"series":"link",chapter:"",bearer:false,pages:1});
    }catch(err){notify((err as Error).message);}
    finally{working(false);}
  }
  function choose(row?:Revision){
    search("");suggest(undefined);pick(undefined);setItem(row);set(row?JSON.parse(row.config_json):initial);show([]);describe("");review(false);sample("");
  }
  const dirty=!item || JSON.stringify(config)!==JSON.stringify(JSON.parse(item.config_json));
  function edit(patch:Partial<Config>){
    set({...config,...patch});show([]);describe("");review(false);
  }
  async function submit(action:string){
    if(busy)return;
    if(["activate","disable","archive"].includes(action) && !window.confirm(
      action+" · "+config.key+" · "+item?.title+"? This can change the default source for "+item?.affected+" library entries. Personal source choices stay in place."))return;
    working(true);
    try{
      const preview=await request<{items:Sample[];synopsis:string}>("admin/sources","POST",{
        action,key:config.key,revision:item?.revision||0,version:item?.id||0,
        config,data:action==="preview"?data:"",reviewed,
      });
      const rows=preview.items;describe(preview.synopsis);
      if(action==="preview"){show(rows);return;}
      const latest=await registry.refetch();
      if(action==="draft"){
        setPages([0]);choose();notify("Draft saved. Open the new revision to test it.");
      }else if(action==="test"){
        setItem(latest.data?.find(r=>r.id===item?.id));show(rows);notify("Test passed. Review the sample before activation.");
      }else {choose();notify("Source updated");}
    }catch(err){notify((err as Error).message);}
    finally{working(false);}
  }
  function field(k:keyof Config,label:string,hint="",locked=false){
    return <label>{label}<input disabled={locked||busy} type={typeof config[k]==="number"?"number":"text"}
      value={String(config[k])} placeholder={hint} onChange={ev=>edit({[k]:typeof config[k]==="number"?Number(ev.target.value):ev.target.value})}/></label>;
  }
  return <div className="stack">
    <section className="panel stack">
      <div className="row wrap between"><h2>Source Manager</h2>
        <button disabled={busy} onClick={()=>choose()}>New source</button></div>
      <details><summary>Built-in sources</summary>
        <p>MangaBaka and Kitsu provide catalogue details. MangaUpdates supplies catalogue and release data. MangaDex supplies English chapters. Lily also supports English Wikisource subpages. WEBTOON and MADNovels need a series address and authorized access. Built-in adapters retain their own attribution and availability rules.</p>
      </details>
      <p>Built-in catalogue and chart settings stay above. Register an edition link or test a release feed here. Enter a title and a public URL below. Checking them only searches this catalogue. A draft leaves the current revision running.</p>
      {registry.isError&&<button onClick={()=>registry.refetch()}>Retry loading sources</button>}
      {!registry.data?.length&&<small>No revisions on this page.</small>}
      {registry.data?.map(r=><button key={r.id} className="stack" disabled={busy} aria-pressed={item?.id===r.id} onClick={()=>choose(r)}>
        <strong>{r.source_key} · #{r.id} · {r.title||"Check edition"}</strong>
        <small>{r.id===r.live_id?"Active":r.state==="active"?"Inactive revision":r.state} · {r.tested?"Tested "+r.tested:"Untested"} · {r.affected} entries without personal overrides</small>
        {r.problem&&<small>{r.problem}</small>}
      </button>)}
      <div className="row wrap">
        {pages.length>1&&<button onClick={()=>{choose();setPages(pages.slice(0,-1));}}>Newer revisions</button>}
        {registry.data?.length===25&&<button onClick={()=>{choose();setPages([...pages,registry.data![24].id]);}}>Older revisions</button>}
      </div>
    </section>
    <section className="panel stack">
      <h2>{item?"Revision "+item.id:"Register an edition"}</h2>
      <small>Use public URLs only. Never paste tokens, private reader data or signed links.</small>
      {!item&&<>
        {config.edition&&!selected&&<small>Selected edition · {config.format} · {config.edition} <button type="button" disabled={busy} onClick={()=>choose()}>Clear</button></small>}
        <label>Find the edition<input value={term} disabled={busy} placeholder="Title or alias" onChange={e=>{search(e.target.value);suggest(undefined);if(config.edition){pick(undefined);edit({edition:""})}}}/></label>
        <label>Series or feed URL<input disabled={busy} value={config.endpoint} placeholder="https://…" onChange={e=>{suggest(undefined);edit({endpoint:e.target.value.trim(),key:"",remote:"",method:"link"});}}/></label>
        <button disabled={busy||(!term.trim()&&!config.endpoint)} onClick={lookup}>Check link and find titles</button>
        {suggestion&&<>
          <small>{suggestion.capability} {suggestion.adapter&&!suggestion.online&&"Online access is off. Save a browser link or review provider permissions."}</small>
          {!!suggestion.duplicates?.length&&<strong>Already registered · {suggestion.duplicates.join(", ")}. Check existing revisions first.</strong>}
          {term&&!suggestion.editions.length&&<small>No local matches. Load the title in Discover or try another alias.</small>}
          {suggestion.editions.map(e=><button disabled={busy} key={e.edition_uid} aria-pressed={config.edition===e.edition_uid} onClick={()=>{pick(e);edit({edition:e.edition_uid,format:e.format});}}>
            {e.title} · {e.format} · {e.authors||"Unknown author"} · #{e.id}</button>)}
        </>}
        {selected&&<><strong>Selected · {selected.title} · {selected.format}</strong><Explain key={selected.id} focus="source" subject={selected.id}/></>}
      </>}
      <label>Use this source for<select disabled={busy} value={config.method} onChange={ev=>{
        const method=ev.target.value,[rows,label,title]=presets[method];
        edit({method,rows,label,title,synopsis:"",identity:"",chapter:"",bearer:false,pages:1});
      }}>{Object.keys(presets).map(m=><option key={m} value={m}>{m==="link"?"Browser link only":m==="series"?"Built-in chapter list":m.toUpperCase()+" feed"}</option>)}</select></label>
      {item&&field("endpoint",manual||native?"Series link":"Release endpoint")}
      <details><summary>Advanced · identifiers, format and language</summary><div className="stack">
        {field("key","Source key","north_press",!!item)}
        {field("edition","Edition UUID","Select a title above",!!item)}
        <label>Format<select disabled={busy} value={config.format} onChange={ev=>edit({format:ev.target.value})}>
          {["manga","manhwa","manhua","novel"].map(m=><option key={m}>{m}</option>)}</select></label>
        {field("language","Language","en")}{field("remote","Provider series ID","series-42")}
        {field("priority","Priority · 1 is highest, 100 is lowest")}
      </div></details>
      {native&&<>{field("permission","Permission evidence")}<small>Testing loads the first public chapter list for this series. Check the exact edition before activation.</small></>}
      {!manual&&!native&&<>
        {field("chapter","Optional chapter link · use {link} for same-site feed URLs","https://example.org/read/{id}/{chapter}")}
        <small>JSON uses dotted field names. HTML and XML support simple selectors. Link each row to this series or use a dedicated endpoint containing {"{id}"}.</small>
        {field("synopsis","Optional series synopsis · document level")}{field("rows","Release rows")}{field("label","Chapter field")}{field("title","Optional release title")}{field("identity","Optional series ID field")}
        <details><summary>Schedule and credentials</summary><div className="stack">
          {field("pages","Pages per check · 1 to 3, use {page} for pagination")}
          {field("hours","Hours between checks · 6 to 168")}
          <label className="row"><input type="checkbox" checked={config.bearer} onChange={ev=>edit({bearer:ev.target.checked})}/>Use this source’s operator-supplied bearer token</label>
        </div></details>
        <label>Permission evidence<input value={config.permission} onChange={ev=>edit({permission:ev.target.value})} placeholder="Terms reference, allowed uses and review date"/></label>
        <label>Offline sample<textarea value={data} onChange={ev=>sample(ev.target.value)} placeholder="Paste a small public example here"/></label>
      </>}

      <div className="row wrap">
        {!native&&<button disabled={busy} onClick={()=>submit("preview")}>Preview offline</button>}
        <button disabled={busy||!dirty||!config.key||!config.edition||!config.remote||!config.endpoint} onClick={()=>submit("draft")}>Save new revision</button>
      </div>
      {item&&!dirty&&<>
        <label className="row"><input type="checkbox" checked={reviewed} onChange={ev=>review(ev.target.checked)}/>
          I checked this edition and language{manual?".":" and verified automated access, storage and display rights."}</label>
        <div className="row wrap">
          <button disabled={busy||!reviewed} onClick={()=>submit("test")}>{manual?"Validate link":"Run bounded live test"}</button>
          <button disabled={busy||!reviewed||!item.tested||item.id===item.live_id} onClick={()=>submit("activate")}>Activate this revision</button>
          {item.live_id===item.id&&<button disabled={busy} onClick={()=>submit("disable")}>Disable source</button>}
          {!item.live_id&&<button disabled={busy} onClick={()=>submit("archive")}>Archive source</button>}
        </div>
      </>}
      <div aria-live="polite" className="stack">
        {busy&&<small>Checking source…</small>}
        {synopsis&&<p>{synopsis}</p>}
        {results.map(r=><small key={r.label} style={{overflowWrap:"anywhere"}}>{r.label} · {r.title} {r.readerUrl}</small>)}
      </div>
    </section>
  </div>;
}
