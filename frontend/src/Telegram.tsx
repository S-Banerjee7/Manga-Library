import {readerZone} from "./clock";
import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { Send, Bell, BookMarked, History, Smartphone } from "lucide-react";
import { type Page, date, useData, request, notify, save, useUI } from "./api";
import { Button } from "./components/ui/button";

type Chat = {slot:number; nickname:string; ending:string; paused:number; uses:number;
  last_used?:string; connected:string; last_report?:string; delivery_error:number};
type Status = {state:string; bot:string; links:Chat[]; blocked:number; monthly:number;
  shared_lists?:number; alert_revision?:number; saved_alerts?:number; excluded?:{id:number;title:string;status:string}[];
  alerts:number; tracking:{id:number; title:string; format?:string; chapter:string}[];
  events:{slot:number; action:string; created:string}[]};
type Pair = {url:string;code:string};
const options = [[1,"Favorites"],[2,"Bookmarks"],[4,"Custom list"],[8,"Full library"]] as const;

const statusOptions = [[16,"Reading"],[32,"Rereading"],[64,"Plan to Read"],[128,"On Hold"],[256,"Completed"],[512,"Unclassified"]] as const;

const actions:Record<string,string>={
  backup:"Backup requested",backups:"Backup history requested",backupstatus:"Backup status requested",dbstatus:"Database status requested",
  birthday:"Birthday question",start:"Reading menu",menu:"Reading menu",help:"Help requested",admin:"Admin menu",
  alerts:"Alert settings",search:"Library search",find:"Chapter search",dex:"Chapter search",catalog:"Catalogue search",
  catalogue:"Catalogue search",trending:"Trending request",bookinfo:"Title details",foryou:"Recommendations requested",
  progress:"Progress check",status:"Reading status",reread:"Reread request",read:"Chapter update requested",
  undo:"Undo requested",unlink:"Disconnect requested",save:"Save requested",remove:"Removal requested",
  chapter:"Chapter links",plus:"Chapter update requested",library:"Library request",track:"Tracking settings",
  tracking:"Tracking settings",mark:"Progress change requested",weekly:"Weekly report requested",month:"Monthly report requested",
  latest:"New chapter check",recent:"Recent reading",add:"Add title requested",pausechat:"Pause requested",export:"Export requested"
};
const changes:Record<string,string>={
  block:"Access blocked",allow:"Access allowed",toggle:"Alerts updated",preferences:"Alerts updated",
  recap:"Recap preference updated",exclude:"Title muted",include:"Title unmuted",track:"Tracking added",
  untrack:"Tracking removed",pause:"Connection paused",resume:"Connection resumed",rename:"Connection renamed",
  unlink:"Chat disconnected",cancel:"Connection request cancelled",revoke:"Connections revoked"
};
export function activity(events:Status["events"],admin:boolean){
  const groups=new Map<string,{label:string;day:string;count:number}>();
  for(const [i,event] of events.entries()){
    const day=date(event.created);
    const action=event.action;
    const label=admin?(event.slot?"Chat "+event.slot+" · ":"")+action:
      action==="Chat linked"?action:action.startsWith("/")?actions[action.slice(1)]:
      /^(Admin|Settings) · /.test(action)?changes[action.split(" · ")[1]]:undefined;
    if(!label)continue;
    const key=admin?String(i):day+"|"+label;
    const old=groups.get(key);
    if(old)old.count++;
    else groups.set(key,{label,day,count:1});
  }
  return Array.from(groups.values());
}
export function Telegram({reader,name}:{reader?:number;name?:string}) {
  const [pair,setPair]=useState<Pair>();
  const [busy,lock]=useState(false);
  const saving=useUI(s=>s.saving);
  const [query,search]=useState("");
  const [term,filter]=useState("");
  const [advanced,expand]=useState(false);
  const [scope,choose]=useState("Library");
  const [page,turn]=useState(0);
  const [find,setFind]=useState("");
  const [match,setMatch]=useState("");
  useEffect(()=>{
    const timer=setTimeout(()=>{setMatch(find.trim());turn(0)},280);
    return ()=>clearTimeout(timer);
  },[find]);
  const params=new URLSearchParams({size:"8",page:String(page),name:match,sort:"Title"});
  if(scope==="Favorites")params.set("favorite","true");
  else if(scope==="Custom")params.set("tracked","true");
  else if(scope==="Bookmarks")params.set("alertBookmarks","true");
  else if(scope!=="Library")params.set("status",scope);
  const titles=useData<Page>("library?"+params,undefined,advanced && !reader);
  const path=reader?"admin/telegram/"+reader:"telegram";
  const {data:d,refetch,isError}=useData<Status>(path,pair?5000:30000);
  const choices=useData<Page>("library?size=12&name="+encodeURIComponent(term),undefined,!reader && !!term);
  useEffect(()=>{
    const timer=setTimeout(()=>filter(query.trim()),320);
    return ()=>clearTimeout(timer);
  },[query]);
  const count=d?.links.length??0;
  useEffect(()=>{
    setPair(undefined);
  },[count]);
  useEffect(()=>{
    if(!pair)return;
    const timer=setTimeout(()=>setPair(undefined),300000);
    return ()=>clearTimeout(timer);
  },[pair]);

  async function connect() {
    lock(true);
    try { setPair(await request<Pair>("telegram/link","POST",{})); }
    catch (err) { notify((err as Error).message); }
    finally { lock(false); }
  }

  const change=(action:string,fields:Record<string,unknown>={})=>
    save(path+"/manage",{action,expectedRevision:d?.alert_revision,...fields},"POST","Settings updated");
  if(isError)return <button onClick={()=>refetch()}>Retry Telegram settings</button>;
  if(!d)return <div className="skeleton"/>;
  const disabled=busy||saving;
  const recent=activity(d.events??[],!!reader);
  const active=d.state==="ready"&&!d.blocked&&d.links.some(chat=>!chat.paused);
  const excluded=d.excluded??[];
  const muted=new Set(excluded.map(e=>e.id));
  const lists=(items:ReadonlyArray<readonly [number,string]>)=><div className="lilyOptions">
    {items.map(([flag,label])=><label key={flag}>
      <input type="checkbox" checked={!!(d.alerts&flag)} disabled={disabled}
        onChange={()=>change("toggle",{alerts:flag})}/><span>{label}</span>
    </label>)}
  </div>;
  return <section className="panel lily stack" aria-label="Telegram">
    <div className="row wrap between">
      <h2 className="row"><Send/> Telegram {name && "· @"+name}</h2>
      <small>{count} / 2 linked · {d.blocked?"Blocked":d.state==="ready"?"Online":d.state.replace("_"," ")}</small>
    </div>
    {!reader && <p>Connect a private chat to check progress, send reading notes and get chapter alerts.
      Use <code>/status</code> to change a title’s reading status.</p>}
    {reader && <div className="row wrap">
      <Button variant="outline" disabled={disabled} onClick={()=>{
        if(d.blocked || confirm("Block bot access and disconnect both chats for @"+name+"?")) void change(d.blocked?"allow":"block");
      }}>{d.blocked?"Allow linking":"Block & disconnect"}</Button>
      <button disabled={disabled} onClick={()=>change("cancel")}>Cancel unused link</button>
    </div>}
    {d.links.map(chat=><article className="lilyChat stack small" key={chat.slot}>
      <div className="row between wrap">
        <strong className="row"><Smartphone/>{chat.nickname || "Chat "+chat.slot} · •••{chat.ending}</strong>
        <small>{chat.paused?"Paused":chat.delivery_error?"Delivery needs attention":"Connected"}</small>
      </div>
      <small>Linked {date(chat.connected)} · {chat.uses} interactions · Last used {date(chat.last_used)}</small>
      <div className="row wrap">
        <button disabled={disabled} onClick={()=>{
          const value=prompt("Connection name (up to 40 characters)",chat.nickname);
          if(value!==null) void change("rename",{slot:chat.slot,name:value});
        }}>Rename</button>
        <button disabled={disabled} onClick={()=>change(chat.paused?"resume":"pause",{slot:chat.slot})}>{chat.paused?"Resume":"Pause"}</button>
        <button className="danger" disabled={disabled} onClick={()=>{
          if(confirm("Disconnect chat ending "+chat.ending+"? Reconnecting requires a new link.")) void change("unlink",{slot:chat.slot});
        }}>Disconnect</button>
      </div>
    </article>)}
    {count>1 && <button className="danger" disabled={disabled} onClick={()=>{
      if(confirm("Disconnect both chats and cancel pending links?")) void change("revoke");
    }}>Disconnect all chats</button>}
    {!reader && !d.blocked && (d.state!=="ready" ?
      <p>{d.state==="disabled"?"Telegram connections are turned off.":"Lily is offline. Try again later or ask an administrator for help."} <button onClick={()=>refetch()}>Check again</button></p>
      : pair ? <div className="lilyChat stack small">
        <strong>Finish pairing with @{d.bot}</strong>
        <p>Tap Start in the new chat within five minutes. Keep the link private.</p>
        <div className="row wrap">
          <a href={pair.url} target="_blank" rel="noreferrer">Open Telegram ↗</a>
          <button onClick={()=>refetch()}>Check connection</button>
          <button disabled={disabled} onClick={async()=>{if(await change("cancel"))setPair(undefined);}}>Cancel link</button>
        </div>
        <details><summary>Link on another device</summary>
          <p>Send this once to @{d.bot} in private.</p><code>/link {pair.code}</code>
        </details>
      </div> : <div className="row wrap">
        {count<2 && <Button disabled={disabled} onClick={()=>{if(confirm("Link this chat and use your saved Telegram preferences for future notifications?"))void connect()}}><Send/>{count?"Connect second account":"Connect Telegram"}</Button>}
        {!!count && <a href={"https://t.me/"+d.bot} target="_blank" rel="noreferrer">Open Telegram ↗</a>}
      </div>)}
    <div className="stack small">
      <strong className="row"><Bell/> Release notifications</strong>
      <p>Choose any combination of lists and reading statuses. Full library remembers your previous choices. Turn it off to restore them, or tap a list to restore and toggle it. Dropped titles stay silent.</p>
      <small>Your website inbox, linked chats and shared-list emails follow these choices. Older email lists stay separate until you switch in Gmail settings. Each matching title counts once.</small>
      {d.alerts===8&&<small>Saved selection · {[...options,...statusOptions].filter(([bit])=>bit&(d.saved_alerts??0)).map(([,label])=>label).join(", ")||"None"}</small>}
      {lists(options)}
      <strong>By reading status</strong>
      {lists(statusOptions)}
      {!d.alerts && <small>{d.shared_lists?"Chapter alerts are off.":"Your website inbox follows the library until you change a list. Existing email choices still apply."}</small>}
      {!reader && <>
        <div className="row between wrap">
          <span>{excluded.length} muted across all lists</span>
          <button aria-expanded={advanced} aria-controls="title-mutes" onClick={()=>expand(!advanced)}>{advanced?"Simple view":"Advanced · Mute titles"}</button>
        </div>
        <div hidden={!advanced} id="title-mutes">
          {advanced && <div className="stack small">
            <strong>Mute individual titles</strong>
            <small>These filters only help you find a title. Muting only stops chapter alerts, across all lists and channels. Replies and account notices are unaffected. Switch back to Simple without losing your choices.</small>
            <select aria-label="Find titles by list or status" value={scope} onChange={e=>{choose(e.target.value);turn(0)}}>
              {["Library","Favorites","Bookmarks","Custom",...statusOptions.map(x=>x[1])].map(n=><option key={n}>{n}</option>)}
            </select>
            <input type="search" value={find} aria-label="Search titles to mute" placeholder="Search your library…" onChange={e=>setFind(e.target.value)}/>
            {titles.isError?<button onClick={()=>titles.refetch()}>Retry titles</button>:!titles.data?<small>Finding titles…</small>:<>
              {!titles.data.rows.length&&<small>No matching titles.</small>}
              {titles.data.rows.map(x=><div key={x.id} className="row between wrap">
                <span className="muteTitle">{x.title} <small>· {x.status}</small></span>
                <button disabled={disabled} onClick={()=>change(muted.has(x.id)?"include":"exclude",{entry:x.id})}>{muted.has(x.id)?"Unmute":"Mute"}</button>
              </div>)}
              {(page>0||titles.data.total>8)&&<div className="row between">
                <button disabled={!page} onClick={()=>turn(page-1)}>Previous</button>
                <small>{page+1} / {Math.max(1,Math.ceil(titles.data.total/8))}</small>
                <button disabled={(page+1)*8>=titles.data.total} onClick={()=>turn(page+1)}>Next</button>
              </div>}
            </>}
            {!!excluded.length&&<details><summary>All muted titles · {excluded.length}</summary>
              {excluded.map(x=><div key={x.id} className="row between wrap">
                <span className="muteTitle">{x.title}</span>
                <button disabled={disabled} onClick={()=>change("include",{entry:x.id})}>Unmute</button>
              </div>)}
            </details>}
          </div>}
        </div>
      </>}
      <label className="recapChoice"><input type="checkbox" checked={!!active&&!!d.monthly} disabled={disabled||!active} onChange={()=>
        change("recap")}/><span>Monthly reading recap · {readerZone.replaceAll("_"," ")}</span></label>
      <small>Lily will alert you about chapters added after the first check. Alerts may arrive late if Glypharyn is offline.</small>
    </div>
    <details open={!!(d.alerts&4)}>
      <summary><BookMarked/> Tracking · {d.tracking.length} custom titles</summary>
      <div className="stack small">
        {!reader && <label>Find a library title
          <input type="search" value={query} onChange={e=>search(e.target.value)} placeholder="Title or alternate name"/>
        </label>}
        {!reader && term && choices.data?.rows.map(x=><div className="row between" key={x.id}>
          <span>{x.canonical||x.title} · {x.format}</span>
          {d.tracking.some(t=>t.id===x.id)?<small>Tracked</small>:<button disabled={disabled}
            onClick={()=>change("track",{entry:x.id})}>Track</button>}
        </div>)}
        {!reader && term && choices.data?.total===0 && <p>No library match. Try a shorter title.</p>}
        {!(d.alerts&4) && <small>Enable Custom list above to receive alerts for these titles.</small>}
        <div className="lilyLog">
          {d.tracking.map(x=><div className="row between" key={x.id}>
            {reader?<span>{x.title}</span>:<Link to={"/title/"+x.id}>{x.title} · {x.format}</Link>}
            <button disabled={disabled} onClick={()=>change("untrack",{entry:x.id})}>Untrack</button>
          </div>)}
        </div>
      </div>
    </details>
    <details><summary><History/> Recent activity</summary>
      <small>{reader?"Up to 30 actions from the past month.":"Recent requests and changes, grouped by day."}</small>
      <div className="lilyLog">{recent.length?recent.map(({label,day,count},i)=>
        <div key={i} className="row wrap between"><span>{label}{count>1?" × "+count:""}</span><small>{day}</small></div>):<small>No recent activity to show.</small>}</div>
      <button onClick={()=>refetch()}>Refresh activity</button>
    </details>
    {!reader && <details><summary>How to update a chapter</summary>
      <p>Send a title and chapter number, like <code>Garden 12</code>. You can also forward a post with the chapter in the caption or PDF name. Lily never opens your files.</p><p>Check the title and tap Save chapter. To undo a change, send <code>/undo</code> followed by the title.</p>
    </details>}
  </section>;
}
