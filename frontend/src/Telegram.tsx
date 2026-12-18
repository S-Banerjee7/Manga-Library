import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { Send, Bell, BookMarked, History, Smartphone } from "lucide-react";
import { type Page, date, useData, request, notify, save, useUI } from "./api";
import { Button } from "./components/ui/button";

type Chat = {slot:number; nickname:string; ending:string; paused:number; uses:number;
  last_used?:string; connected:string; last_report?:string; delivery_error:number};
type Status = {state:string; bot:string; links:Chat[]; blocked:number; monthly:number;
  alerts:number; tracking:{id:number; title:string; format?:string; chapter:string}[];
  events:{slot:number; action:string; created:string}[]};
type Pair = {url:string;code:string};
const options = [[1,"Favorites"],[2,"Bookmarks"],[4,"Custom list"],[8,"Full library"]] as const;

export function Telegram({reader,name}:{reader?:number;name?:string}) {
  const [pair,setPair]=useState<Pair>();
  const [busy,lock]=useState(false);
  const saving=useUI(s=>s.saving);
  const [query,search]=useState("");
  const [term,filter]=useState("");
  const path=reader?"admin/telegram/"+reader:"telegram";
  const {data:d,refetch,isError}=useData<Status>(path,pair?5000:undefined);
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
    save(path+"/manage",{action,...fields},"POST","Telegram settings updated");
  if(isError)return <button onClick={()=>refetch()}>Retry Telegram settings</button>;
  if(!d)return <div className="skeleton"/>;
  const disabled=busy||saving;
  return <section className="panel lily stack" aria-label="Telegram">
    <div className="row wrap between">
      <h2 className="row"><Send/> Telegram {name && "· @"+name}</h2>
      <small>{count} / 2 linked · {d.blocked?"Blocked":d.state==="ready"?"Online":d.state.replace("_"," ")}</small>
    </div>
    {!reader && <p>Connect a private chat to check progress, send reading notes and get chapter alerts.
      Telegram receives your messages and replies. Administrators can review command types and connection activity.</p>}
    {reader && <div className="row wrap">
      <Button variant="outline" disabled={disabled} onClick={()=>{
        if(d.blocked || confirm("Block bot access and disconnect both chats for @"+name+"?")) void change(d.blocked?"allow":"block");
      }}>{d.blocked?"Allow linking":"Block & disconnect"}</Button>
      <button disabled={disabled} onClick={()=>change("cancel")}>Invalidate pending link</button>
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
      <p>{d.state==="disabled"?"Telegram is disabled on this server.":"Check the server configuration if Lily stays offline."} <button onClick={()=>refetch()}>Check again</button></p>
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
        {count<2 && <Button disabled={disabled} onClick={connect}><Send/>{count?"Connect second account":"Connect Telegram"}</Button>}
        {!!count && <a href={"https://t.me/"+d.bot} target="_blank" rel="noreferrer">Open Telegram ↗</a>}
      </div>)}
    <div className="stack small">
      <strong className="row"><Bell/> Release notifications</strong>
      <p>Combine saved lists or select the whole library on its own. Leave all off to mute release alerts. Both chats share these preferences.</p>
      <div className="lilyOptions">
        {options.map(([flag,label])=><label key={flag}>
          <input type="checkbox" checked={!!(d.alerts&flag)} disabled={disabled} onChange={()=>{
            const alerts=flag===8 ? (d.alerts===8?0:8) : (d.alerts&7)^flag;
            void change("preferences",{alerts,monthly:!!d.monthly});
          }}/><span>{label}</span>
        </label>)}
      </div>
      <label className="recapChoice"><input type="checkbox" checked={!!d.monthly} disabled={disabled} onChange={()=>
        change("preferences",{alerts:d.alerts,monthly:!d.monthly})}/><span>Monthly reading recap · India time</span></label>
      <small>Alerts use new source listings. The first check sets a baseline. Delivery resumes when the server wakes.</small>
    </div>
    <details open={!!(d.alerts&4)}>
      <summary><BookMarked/> Tracking · {d.tracking.length} custom titles</summary>
      <div className="stack small">
        {!reader && <label>Find a library title
          <input type="search" value={query} onChange={e=>search(e.target.value)} placeholder="Title or alias"/>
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
      <small>Last 30 actions within 30 days. Message text and files are excluded.</small>
      <div className="lilyLog">{d.events.map((event,i)=>
        <div key={i} className="row wrap between"><span>{event.slot?"Chat "+event.slot+" · ":""}{event.action}</span><small>{date(event.created)}</small></div>)}</div>
      <button onClick={()=>refetch()}>Refresh activity</button>
    </details>
    {!reader && <details><summary>How to update a chapter</summary>
      <p>Send a title followed by a number, such as <code>Garden 12</code>, or forward a post with a chapter caption or PDF filename. Check the edition, then tap Save chapter. Use /undo followed by the title to reverse a mistake. Lily never opens your files.</p>
    </details>}
  </section>;
}
