import {readerZone,calendarDate as date} from "./clock";
import {useState} from "react";
import {Link} from "react-router-dom";
import {TrendingUp,TrendingDown,Minus,CalendarDays,CalendarRange,CalendarCheck} from "lucide-react";
import {useData,client,request,notify} from "./api";

type Board={name:string;start:string;prior:string;current:number;previous:number;through:string;priorThrough:string;priorEnd:string;fullPrevious:number};
const format=(n:number)=>n.toLocaleString(undefined,{maximumFractionDigits:12});
function difference(current:number,previous:number){
  return current===previous?"Unchanged":format(Math.abs(current-previous))+(current>previous?" more":" fewer");
}

export function CalendarBoards({releases=false}:{releases?:boolean}){
  const {data,isError,refetch}=useData<Board[]>("calendar?releases="+releases,60000);
  const [open,show]=useState("");
  if(isError)return <button onClick={()=>refetch()}>Retry calendar totals</button>;
  if(!data)return <div className="skeleton"/>;
  const selected=data.find(x=>x.name===open);
  return <section className="calendarBoards" aria-label={releases?"Chapter increases":"Reading progress"}>
    <div>{data.map((b,index)=>{
      const Icon=[CalendarDays,CalendarRange,CalendarCheck][index];
      const Trend=b.current>b.previous?TrendingUp:b.current<b.previous?TrendingDown:Minus;
      return <button key={b.name} type="button" aria-expanded={open===b.name}
        onClick={()=>show(open===b.name?"":b.name)}>
        <span><Icon size={17}/>{b.name}</span>
        <strong>{format(b.current)}</strong>
        <span className={b.current>b.previous?"gain":b.current<b.previous?"loss":""}>
          <span role="img" aria-label={difference(b.current,b.previous)+" compared with the previous dates"}>
            <Trend aria-hidden="true" size={20}/>
          </span>
        </span>
      </button>
    })}</div>
    {selected&&<p role="status" className="delta">
      {date(selected.start)} – {date(selected.through)} · {format(selected.current)} chapters<br/>
      Comparable dates in the previous {selected.name.toLowerCase()} · {date(selected.prior)} – {date(selected.priorThrough)} · {format(selected.previous)} · {difference(selected.current,selected.previous)}
      {selected.priorThrough!==selected.priorEnd&&<><br/>Full previous {selected.name.toLowerCase()} · {date(selected.prior)} – {date(selected.priorEnd)} · {format(selected.fullPrevious)}</>}
    </p>}
    <small>{releases?"Reported chapter increases across your library":"Active reading credit after corrections and undo"} · Calendar periods in {readerZone.replaceAll("_"," ")} · <Link to="/analytics">Analytics →</Link></small>
  </section>
}

const topics=[[64,"Comment replies"],[1,"Ongoing or resumed"],[2,"On hiatus"],[4,"Cancelled"],[8,"Finished publishing"],[16,"Upcoming"],[32,"Year in review"]] as const;
type Channel="chat"|"mail";
type Delivery={mail_topics:number;chat_topics:number;chat_ready:boolean;mail_ready:boolean;revision:number;
  chat_general:number;mail_general:number;chat_chapters:number;mail_chapters:number;monthly:number};
export function NotificationTopics({email}:{email:boolean}){
  const {data,isError,refetch}=useData<Delivery>("account/topics",30000);
  const [pending,setPending]=useState("");
  async function change(channel:Channel,bit:number,enabled:boolean){
    if(!data||pending)return;
    setPending(channel+bit);
    try{
      await request("account/topics","POST",{channel,bit,enabled,expectedRevision:data.revision});
    }catch(err){notify((err as Error).message)}
    finally{
      await Promise.all(["account/topics","me","telegram","notices"].map(key=>client.invalidateQueries({queryKey:[key]})));
      setPending("");
    }
  }
  if(isError)return <button onClick={()=>refetch()}>Retry preferences</button>;
  if(!data)return <div className="skeleton"/>;
  const ready={mail:email&&data.mail_ready,chat:data.chat_ready};
  function master(channel:Channel){
    const name=channel==="mail"?"Gmail":"Telegram";
    const flags=[...topics.map(([bit])=>!!(data![channel+"_topics" as "mail_topics"|"chat_topics"]&bit)),
      ...(channel==="mail"?[data!.mail_general,data!.mail_chapters]:[data!.chat_general,data!.chat_chapters,data!.monthly])];
    const all=flags.every(Boolean);
    return <button type="button" key={channel} role="checkbox" aria-label={"All optional "+name+" notifications"}
      aria-checked={ready[channel]&&(all?true:flags.some(Boolean)?"mixed":false)}
      style={{padding:"6px 2px",fontSize:"0.8rem"}} disabled={!!pending||!ready[channel]}
      onClick={()=>change(channel,127,!all)}>{!ready[channel]?"Off":all?"✓ All":flags.some(Boolean)?"− Some":"None"}</button>;
  }
  return <section className="topicChoices">
    <h3>Choose your notifications</h3>
    {!ready.mail&&<p><Link to="/settings#gmail">Connect and verify Gmail</Link> when email is available.</p>}
    {!ready.chat&&<p>Telegram delivery is inactive. <Link to="/settings#lily">Connect or resume a chat</Link>.</p>}
    <p>All includes account notices, recaps and chapter alerts from your shared lists. Your selections and muted titles stay saved. Verification and recovery messages are separate.</p>
    <div className="topicMatrix" aria-busy={!!pending}>
      <strong>Send me</strong><strong>Gmail</strong><strong>Telegram</strong>
      <span>All optional</span>{master("mail")}{master("chat")}
      {topics.map(([bit,label])=><div className="topicLine" key={bit}>
        <span>{label}</span>
        {(["mail","chat"] as const).map(channel=>
          <label key={channel}><input type="checkbox" role="switch" aria-label={label+" via "+(channel==="mail"?"Gmail":"Telegram")} aria-busy={pending===channel+bit}
            checked={ready[channel]&&!!(data[channel==="mail"?"mail_topics":"chat_topics"]&bit)}
            disabled={!!pending||!ready[channel]} onChange={e=>change(channel,bit,e.target.checked)}/></label>)}
      </div>)}
    </div>
    <label className="row"><input type="checkbox" checked={ready.chat&&!!data.chat_chapters}
       disabled={!!pending||!ready.chat} onChange={e=>change("chat",128,e.target.checked)}/> Send tracked chapters to Telegram</label>
    <small>Publication changes follow linked editions. Paused chats stay silent. You can always choose lists for your website inbox.</small>
  </section>
}
