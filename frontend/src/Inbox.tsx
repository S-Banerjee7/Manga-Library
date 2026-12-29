import {useRef,useState} from "react";
import {Inbox, X, Heart, BookOpen, MessageCircle} from "lucide-react";
import {Link} from "react-router-dom";
import {useData,date,request,notify,client} from "./api";

type Item={through_id?:number;reply_id?:number;reply_series?:number;id:number;created:string;opened:number;message?:string;target?:number;topic?:number;departure_id?:number;entry_id?:number;title?:string;favorite?:number;label?:string};
type Preferences={tab:string;swipe:number;general:number;items:Item[]};
async function update(action:string,item=0){
  try{
    await request("notices?action="+action+"&item="+item,"POST",{});
    await client.invalidateQueries({queryKey:["notices"]});
    if(action==="delivery")await client.invalidateQueries({queryKey:["account/topics"]});
    if(action==="release"||action==="seen")await client.invalidateQueries({queryKey:["inbox"]});
  }catch{notify("Could not update the inbox. Please retry.")}
}
export function InboxSettings(){
  const ready=useData<{chat_ready:boolean}>("account/topics",30000).data?.chat_ready;
  const {data}=useData<Preferences>("notices",30000);
  return <section className="panel stack"><h2>Inbox</h2>
    <label className="row"><input type="checkbox" disabled={!data} checked={!!data?.swipe}
      onChange={e=>update("swipe",Number(e.target.checked))}/> Swipe left to dismiss</label>
    <label className="row"><input type="checkbox" disabled={!data||!ready} checked={!!ready&&!!data?.general}
      onChange={e=>update("delivery",Number(e.target.checked))}/> Get account alerts on Telegram</label>
    <small>This applies to both chats. Choose which chapter alerts to get under Telegram.</small></section>;
}
// Legacy general notices have no route column. Only match fixed server copy,
// never turn a username, a title or arbitrary notification text into a URL.
export function noticePath(i:Item, general:boolean, admin:boolean) {
  const target=i.target||i.entry_id;
  if(general && i.reply_id) return "/updates?reply="+i.reply_id+"&series="+(i.reply_series||0)+(i.reply_series?"":"&entry="+target);
  if(target) return "/title/"+target+(general&&i.topic===64?"#discussion":"");
  if(!general) return "/library"; // deleted entry
  const text=i.message||"";
  if(admin) {
    if(i.departure_id) return "/admin?tab=departures&focus="+i.departure_id;
    if(text==="A new reader joined.") return "/admin?tab=readers";
    if(text==="A reader connected a Telegram chat.") return "/admin?tab=telegram";
    if(text==="A comment needs review.") return "/admin#moderation";
    if(text.startsWith("Monthly backup ") || text.startsWith("Dropbox backup ")) return "/backup#database";
  }
  if(text.startsWith("A new Telegram chat") || text.startsWith("Your permissions were updated"))return "/settings#lily";
  if(text.startsWith("Your verified email") || text.startsWith("Gmail disconnected."))return "/settings#gmail";
  if(text.startsWith("Your administrator changed your username"))return "/settings#security";
  return i.topic ? "/library" : "/settings";
}

export function ReleaseInbox(){
  const admin=useData<{role:string}>("me").data?.role==="ADMIN";
  const dialog=useRef<HTMLDialogElement>(null);
  const [clearing,setClearing]=useState(false);
  const pendingClear=useRef(false);
  const [favorites,show]=useState(false);
  const [tab,choose]=useState("");
  const start=useRef<{x:number;y:number}|null>(null);
  const swiped=useRef(false);
  const news=useData<Preferences>("notices",60000);
  const feed=useData<Item[]>("inbox",60000);
  const general=(tab||news.data?.tab)==="general";
  const notices=news.data?.items||[],updates=feed.data||[];
  const count=(rows:Item[])=>rows.filter(r=>!r.opened).length;
  const g=count(notices),u=count(updates);
  const items=general?notices:updates.filter(i=>!favorites||i.favorite);
  async function clearSection(){
    if(pendingClear.current||!items.length)return;
    pendingClear.current=true;
    setClearing(true);
    const action=general?"clear-general":favorites?"clear-favorites":"clear-updates";
    const through=items[0].through_id;
    const rows=Array.from(dialog.current?.querySelectorAll<HTMLElement>(".mailRow")??[]);
    const motions=matchMedia("(prefers-reduced-motion: reduce)").matches?[]:
      rows.map((row,i)=>row.animate([{transform:"translateX(0)",opacity:1},{transform:"translateX(-105%)",opacity:0}],
        {duration:190,delay:Math.min(i*22,140),fill:"forwards",easing:"ease-in"}));
    try{
      const result=request("notices?action="+action+"&item="+through,"POST",{}).then(()=>true,()=>false);
      const [ok]=await Promise.all([result,Promise.allSettled(motions.map(m=>m.finished))]);
      const refreshed=await (general?news:feed).refetch();
      if(!ok||refreshed.isError)notify("Couldn’t confirm all dismissals. Refresh the inbox to check.");
    }finally{
      motions.forEach(m=>m.cancel());
      pendingClear.current=false;
      setClearing(false);
    }
  }
  async function dismiss(id:number,row:HTMLElement){
    if(pendingClear.current)return;
    if(row.dataset.leaving)return;
    row.dataset.leaving="yes";
    const motion=matchMedia("(prefers-reduced-motion: reduce)").matches?null:
      row.animate([{transform:"translateX(0)",opacity:1},{transform:"translateX(-105%)",opacity:0}],
        {duration:210,easing:"ease-in",fill:"forwards"});
    await motion?.finished.catch(()=>{});
    try{await update(general?"dismiss":"release",id)}
    finally{motion?.cancel();delete row.dataset.leaving}
  }
  function change(value:string){choose(value);void update(value)}
  return <>
    <button aria-label={"Release inbox · "+g+" general and "+u+" manga unread"} title="Inbox" className="inboxToggle"
      onClick={()=>{dialog.current?.showModal();void news.refetch();void feed.refetch()}}>
      <Inbox/>{g+u>0&&<i className={g&&u?"both":g?"general":"updates"}/>}
    </button>
    <dialog ref={dialog} className="releaseInbox" aria-label="Release inbox" onClick={e=>{if(e.target===dialog.current)dialog.current.close()}}>
      <section>
        <div className="row between"><h2>Inbox</h2><button aria-label="Close inbox" onClick={()=>dialog.current?.close()}><X/></button></div>
        <div className="mailTabs">
          <button aria-pressed={general} onClick={()=>change("general")}>General {g||""}</button>
          <button aria-pressed={!general} onClick={()=>change("updates")}>Manga updates {u||""}</button>
        </div>
        <div className="row">{general?<small>Replies and account activity</small>:<>
          <button aria-pressed={!favorites} onClick={()=>show(false)}>All titles</button>
          <button aria-pressed={favorites} onClick={()=>show(true)}><Heart size={15}/> Favorites</button></>}</div>
        <div className="inboxItems" key={general?"general":favorites?"favorites":"all"}>
          {(general?news:feed).isError?<button onClick={()=>general?news.refetch():feed.refetch()}>Retry inbox</button>:
          !(general?news.data:feed.data)?<div className="skeleton"/>:!items.length?<p>{general?"You’re all caught up.":"No new chapters here yet."}</p>:
          items.map(i=>{
            const path=noticePath(i,general,admin);
            return <div key={i.id} className={"mailRow "+(i.opened?"read":"fresh")}
              onTouchStart={e=>{swiped.current=false;start.current={x:e.touches[0].clientX,y:e.touches[0].clientY}}}
              onTouchEnd={e=>{
                const t=e.changedTouches[0],s=start.current;
                if(news.data?.swipe&&s&&s.x-t.clientX>72&&Math.abs(s.y-t.clientY)<38){swiped.current=true;void dismiss(i.id,e.currentTarget)}
                start.current=null
              }}>
              <Link to={path}
                onClick={e=>{if(swiped.current){swiped.current=false;e.preventDefault();return}
                  if(path.startsWith("/admin")) {
                    for(const key of ["admin/readers","admin/capacity","staff","admin/operations"])
                      void client.invalidateQueries({queryKey:[key]});
                  }
                  if(!i.opened)void update(general?"open":"seen",i.id);dialog.current?.close()}}>
                <strong>{!i.opened&&<i aria-label="Unread"/>}{!!i.favorite&&"♥ "}{i.message||i.title}</strong>
                <span>{general?<MessageCircle size={14}/>:<><BookOpen size={14}/>Chapter {i.label} · </>}{date(i.created)}</span>
              </Link>
              <button aria-label={"Dismiss "+(i.title||i.message)} onClick={e=>dismiss(i.id,e.currentTarget.parentElement!)}><X size={15}/></button>
            </div>
          })}
        </div>
        <div className="row between wrap">
          {items[0]?.through_id?<button disabled={clearing} onClick={clearSection}
            aria-label={general?"Clear all general notices":favorites?"Clear all favorite updates":"Clear all chapter updates"}>
            {!general&&favorites?"Clear favorites":"Clear all"}</button>:<small>{news.data?.swipe?"Swipe left to dismiss":"Use × to dismiss"}</small>}
          {!!count(items)&&<button disabled={clearing} onClick={async()=>{
            const last=Math.max(...items.map(i=>i.id));
            if(general)await update("read",last);
            else try{await request("inbox/read?through="+last+"&favorites="+favorites,"POST",{});await feed.refetch()}catch{notify("Please retry")}
          }}>Mark as read</button>}</div>
      </section>
    </dialog>
  </>;
}
