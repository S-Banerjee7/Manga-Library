import {useState, useEffect} from "react";
import {Clock3, Mail, BellRing, BookOpen, Send, Inbox, Palette, Activity} from "lucide-react";
import {useData, request, notify, client} from "./api";
import "./delivery.css";

const types={Chapter:"Chapter releases",Threshold:"Unread threshold",Season:"Season complete",Series:"Series complete",Translation:"Translation resumed",Alternate:"Alternate source",Reminder:"Weekly reminder",Milestone:"Reading milestones",Digest:"Scheduled digest"};
type Kind=keyof typeof types;
type Channel="Email"|"Telegram"|"Website";
const channels:Channel[]=["Email","Telegram","Website"];
const kinds=Object.keys(types) as Kind[];
const channelIcon={Email:Mail,Telegram:Send,Website:Inbox};
type Saved<T>={value:T,revision:number};
type Rules={types:Kind[],instant:boolean,bundles:boolean,scheduled:boolean,threshold:number,time:string,frequency:string,quietFrom:string,quietTo:string};
type Policy={enabled:boolean,types:Kind[],attempts:number,retryMinutes:number,groupSize:number,cooldownHours:number,prioritize:boolean};
type Theme={subject:string,intro:string,brand:string,color:string,font:string,logo:string,compact:boolean,progress:boolean,next:boolean,latest:boolean,chapters:boolean};
type Reader={id:number,username:string,linked:boolean,email_chapters:string,mask:number,chat:number,blocked:number,chats:number,mail_topics:number,chat_topics:number};
type Settings={global:Saved<Policy>,channel:Saved<Rules>,defaults:Saved<Rules>,cap?:Saved<Rules>,choice?:Rules,enabled?:Kind[],template:Saved<Theme>,original:Theme,readers:Reader[],zone?:string};
const admin="admin/reading-delivery",mine="account/reading-delivery";
function error(e:unknown){notify(e instanceof Error?e.message:"Please try again.")}
async function refresh(){
  await client.invalidateQueries({predicate:q=>String(q.queryKey[0]).startsWith(admin)||q.queryKey[0]===mine});
}
function Toggle({value,label,on}:{value:boolean,label:string,on:(b:boolean)=>void}){
  return <label className="dlToggle"><input type="checkbox" checked={value} onChange={e=>on(e.target.checked)}/><span>{label}</span></label>
}
function Events({value,on}:{value:Kind[],on:(v:Kind[])=>void}){
  return <div className="dlGrid">{kinds.slice(0,-1).map(k=><Toggle key={k} label={types[k]} value={value.includes(k)} on={b=>on(b?[...value,k]:value.filter(t=>t!==k))}/>)}</div>
}
function Limit({label,value,min=1,max,on}:{label:string,value:number,min?:number,max:number,on:(v:number)=>void}){
  return <label>{label}<input type="number" required min={min} max={max} value={Number.isNaN(value)?"":value} onChange={e=>on(e.target.valueAsNumber)}/></label>
}
function Apply({path=admin,body,label="Save changes"}:{path?:string,body:object,label?:string}){
  const [busy,set]=useState(false);
  return <button type="button" className="dlPrimary" disabled={busy} onClick={async e=>{
    if(!e.currentTarget.closest("fieldset")?.querySelector(":invalid")&&
       (path===mine||confirm("Apply this notification policy? Pending messages will be checked again."))){
      set(true);
      try{await request(path,"POST",{...(path===admin?{reader:0}:{}),...body,confirmed:true});await refresh();notify("Notification settings saved.")}
      catch(reason){error(reason)}finally{set(false)}
    }else (e.currentTarget.closest("fieldset")?.querySelector(":invalid") as HTMLInputElement|null)?.reportValidity()
  }}>{busy?"Saving…":label}</button>
}
function RuleForm({saved,scope,channel,reader=0}:{saved:Saved<Rules>,scope:string,channel:Channel,reader?:number}){
  const [v,set]=useState(saved.value);
  const personal=scope==="reader",ceiling=scope==="cap"||scope==="channel";
  return <fieldset className="dlForm">
    <Events value={v.types} on={types=>set({...v,types})}/>
    <div className="dlGrid">
      <Toggle value={v.instant} label="Allow instant" on={instant=>set({...v,instant})}/>
      <Toggle value={v.bundles} label="Allow digests" on={bundles=>set({...v,bundles})}/>
    </div>
    {!v.bundles&&!v.instant?<small>Reading notifications paused.</small>:<>
      <div className="dlGrid">
        <Limit label={ceiling?"Minimum unread":"Unread chapters"} value={v.threshold} max={1000} on={threshold=>set({...v,threshold})}/>
        {v.instant&&v.bundles&&<label>Delivery<select value={v.scheduled?"bundle":"now"} onChange={e=>set({...v,scheduled:e.target.value==="bundle"})}>
          <option value="now">{ceiling?"Reader’s choice":"Instant"}</option><option value="bundle">Scheduled</option>
        </select></label>}
        {!ceiling&&v.bundles&&<>
          <label>Digest frequency<select value={v.frequency} onChange={e=>set({...v,frequency:e.target.value})}>
            <option>Daily</option><option>Twice daily</option><option value="Weekly">Mondays</option></select></label>
          <label>Delivery time<input type="time" required value={v.time} onChange={e=>set({...v,time:e.target.value})}/></label>
        </>}
        <label>Quiet from<input type="time" required value={v.quietFrom} onChange={e=>set({...v,quietFrom:e.target.value})}/></label>
        <label>Quiet until<input type="time" required value={v.quietTo} onChange={e=>set({...v,quietTo:e.target.value})}/></label>
      </div>
      <small>Matching times turn off quiet hours. {v.types.includes("Threshold")?"For threshold-only alerts, uncheck Chapter releases.":""}</small>
    </>}
    <Apply path={personal?mine:admin} body={{channel,scope,reader,revision:saved.revision,rules:v}} label={"Save "+channel.toLowerCase()+" settings"}/>
  </fieldset>
}
type Choices={zone:string,list:{channel:Channel,saved:Saved<Rules>,enabled:Kind[],scheduled:boolean,threshold:number}[]};
export function ReaderDelivery(){
  const q=useData<Choices>(mine);
  return <details className="dl"><summary><Clock3 size={17}/> Reading alerts & schedules</summary>
    <p>Choose how to receive updates for your selected lists. Times use {q.data?.zone??"your time zone"}.</p>
    {q.isError?<button onClick={()=>void q.refetch()}>Retry settings</button>:q.data?.list.map(r=>{
      const Icon=channelIcon[r.channel];
      return <details key={r.channel}><summary><Icon size={16}/>{r.channel}<small>{!r.enabled.length?"Paused":r.scheduled?"Scheduled":"Instant"}</small></summary>
        <small>Subject to your connections and alert lists. {r.enabled.includes("Threshold")?"Minimum "+r.threshold+" linked chapters.":""}</small>
        <RuleForm key={r.saved.revision} scope="reader" channel={r.channel} saved={r.saved}/>
      </details>
    })}
  </details>
}
function Shared({saved}:{saved:Saved<Policy>}){
  const [v,set]=useState(saved.value);
  return <fieldset className="dlForm">
    <Toggle value={v.enabled} label="Enable reading notifications on all channels" on={enabled=>set({...v,enabled})}/>
    <Events value={v.types} on={types=>set({...v,types})}/>
    <div className="dlGrid">
      <Limit label="Attempts per handoff" value={v.attempts} max={8} on={attempts=>set({...v,attempts})}/>
      <Limit label="Minutes between retries" value={v.retryMinutes} max={1440} on={retryMinutes=>set({...v,retryMinutes})}/>
      <Limit label="Titles per digest" value={v.groupSize} max={12} on={groupSize=>set({...v,groupSize})}/>
      <Limit label="Announcement gap in hours" value={v.cooldownHours} min={0} max={168} on={cooldownHours=>set({...v,cooldownHours})}/>
    </div>
    <Toggle value={v.prioritize} label="Prioritize completions and thresholds" on={prioritize=>set({...v,prioritize})}/>
    <Apply body={{scope:"system",global:v,revision:saved.revision}} label="Save shared policy"/>
  </fieldset>
}
function Editor({kind,saved,original}:{kind:Kind,saved:Saved<Theme>,original:Theme}){
  const [v,set]=useState(saved.value),[html,show]=useState(""),[mobile,size]=useState(true);
  useEffect(()=>{
    let active=true;
    const timer=setTimeout(()=>request<{html:string}>(admin+"/sample","POST",{kind,template:v,send:false,confirmed:false})
      .then(r=>{if(active)show(r.html)}).catch(()=>{if(active)show("")}),450);
    return ()=>{clearTimeout(timer);active=false}
  },[v,kind]);
  return <fieldset className="dlForm">
    <label>Subject<input required maxLength={90} value={v.subject} onChange={e=>set({...v,subject:e.target.value})}/></label>
    <label>Introduction<textarea maxLength={240} rows={2} value={v.intro} onChange={e=>set({...v,intro:e.target.value})}/></label>
    <div className="dlGrid">
      <label>Brand<input required maxLength={32} value={v.brand} onChange={e=>set({...v,brand:e.target.value})}/></label>
      <label>Accent<input type="color" value={v.color} onChange={e=>set({...v,color:e.target.value})}/></label>
      <label>Logo<select value={v.logo} onChange={e=>set({...v,logo:e.target.value})}><option>Glypharyn</option><option>Lily</option><option>None</option></select></label>
      <label>Typeface<select value={v.font} onChange={e=>set({...v,font:e.target.value})}><option>Arial</option><option>Georgia</option><option>Verdana</option></select></label>
      {(["compact","progress","next","latest","chapters"] as const).map((key,i)=>
        <Toggle key={key} value={v[key]} label={["Compact layout","Reading progress","Read next","Latest chapter","All chapters"][i]} on={b=>set({...v,[key]:b})}/>)}
    </div>
    <div className="row wrap"><button onClick={()=>size(true)} aria-pressed={mobile}>Mobile</button><button onClick={()=>size(false)} aria-pressed={!mobile}>Desktop</button>
      <button onClick={()=>set(original)}>Restore default draft</button></div>
    {html?<iframe sandbox="" referrerPolicy="no-referrer" title="Sample notification" srcDoc={html} style={{width:mobile?340:610}}/>:<small>Waiting for a valid preview…</small>}
    <div className="row wrap"><Apply body={{scope:"template",kind,template:v,revision:saved.revision}} label="Save template"/>
      <button disabled={!html} onClick={async()=>{
        if(!confirm("Send this sample to your own verified Gmail?"))return;
        try{const r=await request<{status:string}>(admin+"/sample","POST",{kind,template:v,send:true,confirmed:true});notify(r.status==="Accepted"?"Gmail accepted the sample. Check your inbox.":"Test result · "+r.status)}
        catch(reason){error(reason)}
      }}>Send sample to me</button></div>
  </fieldset>
}
type RecordRow={id:number,username:string,channel:Channel,kind:Kind,state:string,created:string,updated:string,due:string,attempts:number,reason?:string,duplicates:number};
type Log={items:RecordRow[],stats:{state:string,total:number,attempts:number,retries:number,duplicates:number}[]};
function Monitor({readers}:{readers:Reader[]}){
  const [params,filter]=useState("channel=Email"),[before,page]=useState(0);
  const q=useData<Log>(admin+"/log?"+params+"&before="+before,30000);
  const stats=q.data?.stats??[],items=q.data?.items??[];
  async function update(id:number,action:string){
    if(!confirm(action==="retry"?"Recheck eligibility and retry this failed handoff?":"Cancel this pending notification?"))return;
    try{await request(admin+"/queue","POST",{action,id,confirmed:true});await q.refetch()}catch(reason){error(reason)}
  }
  return <div className="stack">
    <form className="dlGrid" onSubmit={e=>{e.preventDefault();const params=new URLSearchParams();new FormData(e.currentTarget).forEach((v,k)=>{if(v)params.set(k,String(v))});filter(params.toString());page(0)}}>
      <label>Search<input name="search" placeholder="Reader, status, reason" maxLength={64}/></label>
      <label>Reader<select name="reader"><option value="">Everyone</option>{readers.map(r=><option key={r.id} value={r.id}>{r.username}</option>)}</select></label>
      <label>Channel<select name="channel" defaultValue="Email"><option value="">All</option>{channels.map(c=><option key={c}>{c}</option>)}</select></label>
      <label>Event<select name="kind"><option value="">All</option>{kinds.slice(0,-1).map(k=><option key={k} value={k}>{types[k]}</option>)}</select></label>
      <label>From · UTC<input type="date" name="from"/></label><label>Through · UTC<input type="date" name="until"/></label>
      <button className="dlPrimary">Apply filters</button><button type="button" onClick={()=>void q.refetch()}>Refresh</button>
    </form>
    <small>Last 45 days · Accepted means the provider accepted the request. Inbox receipt is unknown.</small>
    {q.isError?<p role="alert">Couldn’t load delivery records.</p>:!q.data?<small>Checking…</small>:<>
      <div className="dlGrid">{stats.map(s=><div className="dlCount" key={s.state}><strong>{s.total} · {s.state}</strong>
        <small>{s.attempts} attempts · {s.retries} retries · {s.duplicates} duplicates blocked</small></div>)}</div>
      {!items.length&&<p>No matching reading alerts.</p>}
      {items.map(r=><div className="dlRecord" key={r.id}>
        <strong>{r.username} · {types[r.kind]}</strong>
        <span>{r.channel} · {r.state} · {r.attempts} attempts</span>
        <small>#{r.id} · Created {r.created} · Updated {r.updated} UTC</small>
        {r.reason&&<span>{r.reason}</span>}
        {["Queued","Retry"].includes(r.state)&&<div>Due {r.due} UTC <button onClick={()=>update(r.id,"cancel")}>Cancel send</button></div>}
        {r.state==="Failed"&&<button onClick={()=>update(r.id,"retry")}>Retry failed delivery</button>}
      </div>)}
      <div className="row wrap">{!!before&&<button onClick={()=>page(0)}>Newest</button>}{items.length===40&&<button onClick={()=>page(items[39].id)}>Older</button>}</div>
    </>}
  </div>
}
function Announce(){
  const [query,search]=useState(""),[list,show]=useState<{id:number,title:string,format:string}[]>([]),[edition,pick]=useState(""),[label,change]=useState(""),[kind,set]=useState("Season");
  return <div className="stack"><small>Confirm the source announcement first. Only editions with the specified linked chapter qualify.</small>
    <div className="row wrap"><input aria-label="Title to announce" placeholder="Search catalogue" value={query} onChange={e=>{search(e.target.value);show([]);pick("")}}/>
      <button disabled={query.trim().length<2} onClick={()=>request<typeof list>(admin+"/editions?query="+encodeURIComponent(query)).then(show).catch(error)}>Search</button></div>
    <label>Edition<select value={edition} onChange={e=>pick(e.target.value)}><option value="">Select title</option>
      {list.map(r=><option value={r.id} key={r.id}>{r.title} · {r.format}</option>)}</select></label>
    <div className="dlGrid">
      <label>Event<select value={kind} onChange={e=>set(e.target.value)}>{(["Season","Translation","Alternate"] as Kind[]).map(k=><option key={k} value={k}>{types[k]}</option>)}</select></label>
      <label>Verified chapter<input value={label} onChange={e=>change(e.target.value)} maxLength={24}/></label>
    </div>
    <button disabled={!edition||!label} onClick={async()=>{
      if(!confirm("Confirm this event for "+list.find(r=>String(r.id)===edition)?.title+" · "+label+"? Eligible readers may be notified immediately."))return;
      try{const r=await request<{eligibleEditions:number}>(admin+"/announce","POST",{edition:Number(edition),label,kind,confirmed:true});notify(r.eligibleEditions+" matching entries checked. See delivery records.");pick("")}catch(reason){error(reason)}
    }}>Confirm announcement</button>
  </div>
}
export function MailCentre({children}:{children:React.ReactNode}){
  const [templates,openTemplates]=useState(false),[access,openAccess]=useState(false);
  const [config,show]=useState(true),[channel,select]=useState<Channel>("Email"),[reader,pick]=useState(0),[kind,choose]=useState<Kind>("Chapter");
  // A template switch must not unmount the open panel or reset unrelated policy edits.
  const q=useData<Settings>(admin+"?channel="+channel+"&reader="+reader+"&kind=Chapter",undefined,!config);
  const sample=useData<Settings>(admin+"?channel=Email&reader=0&kind="+kind,undefined,!config&&templates);
  const data=q.data;
  return <div className="dl stack">
    <div className="dlTabs"><button aria-pressed={config} onClick={()=>show(true)}><Mail size={17}/>Email Configuration</button>
      <button aria-pressed={!config} onClick={()=>show(false)}><BellRing size={17}/>Email Notifications</button></div>
    {config?children:q.isError?<button onClick={()=>void q.refetch()}>Retry policies</button>:!data?<div className="skeleton"/>:<>
      <div className="panel stack">
        <h2>Reading notifications</h2>
        <small>Shared limits apply first. A channel or reader can narrow them. Verification and password resets stay separate.</small>
        <details><summary>Shared policy</summary><Shared key={data.global.revision} saved={data.global}/></details>
        <div className="dlTabs">{channels.map(c=>{const Icon=channelIcon[c];return <button key={c} aria-pressed={channel===c} onClick={()=>select(c)}><Icon size={16}/>{c}</button>})}</div>
        <details key={channel+"rules"}><summary>{channel} limits</summary>
          <RuleForm key={data.channel.revision} saved={data.channel} scope="channel" channel={channel}/></details>
        <details key={channel+"defaults"}><summary>Reader defaults</summary>
          <small>Applies until a reader saves a personal schedule.</small>
          <RuleForm key={data.defaults.revision} saved={data.defaults} scope="default" channel={channel}/></details>
        <details open={access} onToggle={e=>openAccess(e.currentTarget.open)}><summary>Reader access & limits</summary>
          <label>Reader<select value={reader} onChange={e=>pick(+e.target.value)}><option value={0}>Choose a reader</option>{data.readers.map(r=><option key={r.id} value={r.id}>{r.username}</option>)}</select></label>
          {data.readers.filter(r=>r.id===reader).map(r=><div className="dlCount" key={r.id}>
            <strong>{data.zone} · {channel}</strong>
            <small>Email · {r.linked?r.email_chapters:"No verified address"} · Telegram · {r.blocked?"Blocked":r.chat?r.chats+" active chats":"Chapter alerts off"} · Shared lists {r.mask?"on":"off"}</small>
            <small>Reader selection · {data.choice?.types.map(k=>types[k]).join(", ")||"None"} · {data.choice?.scheduled?"Digest":"Instant"} · {data.choice?.time}</small>
            <small>Allowed before title and connection checks · {data.enabled?.map(k=>types[k]).join(", ")||"None"}</small>
          </div>)}
          {data.cap&&<RuleForm key={[reader,channel,data.cap.revision].join("-")} saved={data.cap} scope="cap" reader={reader} channel={channel}/>}
        </details>
      </div>
      <details className="panel" open={templates} onToggle={e=>openTemplates(e.currentTarget.open)}><summary><Palette size={18}/> Email templates</summary>
        <label>Template<select aria-label="Template" value={kind} onChange={e=>choose(e.target.value as Kind)}>{kinds.map(k=><option value={k} key={k}>{types[k]}</option>)}</select></label>
        {templates&&(sample.isError?<button onClick={()=>void sample.refetch()}>Retry template</button>:
          !sample.data?<small role="status">Loading template…</small>:
          <Editor key={kind+sample.data.template.revision} kind={kind} saved={sample.data.template} original={sample.data.original}/>)}
      </details>
      <details className="panel"><summary><BookOpen size={18}/> Confirm a catalogue event</summary><Announce/></details>
      <details className="panel"><summary><Activity size={18}/> Queue & delivery activity</summary><Monitor readers={data.readers}/></details>
    </>}
  </div>
}
