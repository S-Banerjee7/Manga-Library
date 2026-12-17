import { useRef, useState } from "react";
import { Inbox, X, Heart } from "lucide-react";
import { Link } from "react-router-dom";
import { useData, date, save } from "./api";

type Alert = {id:number;entry_id:number;favorite:number;title:string;label:string;created:string;opened:number};

export function ReleaseInbox() {
  const dialog=useRef<HTMLDialogElement>(null);
  const [favorites,show]=useState(false);
  const {data,isError,refetch}=useData<Alert[]>("inbox",60000);
  const items=(data||[]).filter(item=>!favorites||item.favorite);
  const unread=data?.filter(item=>!item.opened).length||0;
  return <>
    <button aria-label={"Release inbox · "+unread+" unread"} title="Release inbox" className="inboxToggle"
      onClick={()=>{dialog.current?.showModal(); void refetch();}}>
      <Inbox/>{!!unread&&<i/>}
    </button>
    <dialog className="releaseInbox" ref={dialog} aria-label="Release inbox"
      onClick={e=>{if(e.target===dialog.current)dialog.current.close();}}>
      <section className="stack">
        <div className="row between"><h2>Release inbox</h2>
          <button aria-label="Close inbox" onClick={()=>dialog.current?.close()}><X/></button>
        </div>
        <div className="row wrap">
          <button aria-pressed={!favorites} onClick={()=>show(false)}>All titles</button>
          <button aria-pressed={favorites} onClick={()=>show(true)}><Heart/> Favorites</button>
        </div>
        {isError?<button onClick={()=>refetch()}>Retry inbox</button>:!data?<div className="skeleton"/>:
          !items.length?<p>No new releases here yet. We’ll start with the next increase in a tracked source.</p>:
          <div className="inboxItems">{items.map(item=>
            <Link key={item.id} to={"/title/"+item.entry_id} onClick={()=>dialog.current?.close()}>
              <strong>{!item.opened && <i/>}{!!item.favorite && "♥ "}{item.title}</strong>
              <span>Chapter {item.label} · {date(item.created)}</span>
            </Link>)}</div>}
        {items.some(item=>!item.opened)&&<button onClick={()=>save("inbox/read?through="+Math.max(...items.map(item=>item.id))+"&favorites="+favorites,{})}>Mark as read</button>}
        <small>Favorites appear first. Open a title and choose Edit source & details to switch feeds.</small>
      </section>
    </dialog>
  </>;
}
