import {readerZone} from "./clock";
import {useState} from "react";
import {Link} from "react-router-dom";
import {TrendingUp,TrendingDown,Minus,CalendarDays,CalendarRange,CalendarCheck} from "lucide-react";
import {useData,client,request,notify} from "./api";

type Board={name:string;start:string;prior:string;current:number;previous:number};
const format=(n:number)=>n.toLocaleString(undefined,{maximumFractionDigits:12});
const date=(d:string)=>new Date(d+"T00:00:00").toLocaleDateString(undefined,{day:"numeric",month:"short",year:"numeric"});

export function CalendarBoards({releases=false}:{releases?:boolean}){
  const {data,isError,refetch}=useData<Board[]>("calendar?releases="+releases,60000);
  const [open,show]=useState("");
  if(isError)return <button onClick={()=>refetch()}>Retry calendar totals</button>;
  if(!data)return <div className="skeleton"/>;
  const selected=data.find(x=>x.name===open);
  return <section className="calendarBoards" aria-label={releases?"Chapter increases":"Reading progress"}>
    <header><strong>{releases?"Latest updates":"Recently updated"}</strong>
      <Link to={releases?"/history":"/updates"}>{releases?"My reading":"Latest updates"} →</Link></header>
    <div>{data.map((b,index)=>{
      const Icon=[CalendarDays,CalendarRange,CalendarCheck][index];
      const Trend=b.current>b.previous?TrendingUp:b.current<b.previous?TrendingDown:Minus;
      return <button key={b.name} type="button" aria-expanded={open===b.name}
        onClick={()=>show(open===b.name?"":b.name)}>
        <span><Icon size={17}/>{b.name}</span>
        <strong>{format(b.current)}</strong>
        <span className={b.current>b.previous?"gain":b.current<b.previous?"loss":""}>
          <Trend size={20}/><em>{format(Math.abs(b.current-b.previous))} vs last {b.name.toLowerCase()}</em>
        </span>
      </button>
    })}</div>
    {selected&&<p role="status" className="delta">
      Since {date(selected.start)} · {format(Math.abs(selected.current-selected.previous))} chapters {selected.current===selected.previous?"difference from":selected.current>selected.previous?"more than":"fewer than"} the previous
      {" "+selected.name.toLowerCase()} ({format(selected.previous)} from {date(selected.prior)}).
    </p>}
    <small>{releases?"Reported chapter increases across your library":"Chapters gained between recorded numbers, excluding undos"} · Calendar periods in {readerZone.replaceAll("_"," ")} · <Link to="/analytics">Analytics →</Link></small>
  </section>
}

const topics=[[64,"Comment replies"],[1,"Ongoing or resumed"],[2,"On hiatus"],[4,"Cancelled"],[8,"Finished publishing"],[16,"Upcoming"],[32,"Year in review"]] as const;
export function NotificationTopics({email}:{email:boolean}){
  const {data,isError,refetch}=useData<{mail_topics:number;chat_topics:number}>("account/topics");
  const [pending,setPending]=useState<Record<string,boolean>>({});
  async function change(channel:"mail"|"chat",bit:number,enabled:boolean){
    const key=channel+bit;
    const field=channel==="mail"?"mail_topics":"chat_topics";
    setPending(p=>({...p,[key]:enabled}));
    try{
      await request("account/topics","POST",{channel,bit,enabled});
      await client.cancelQueries({queryKey:["account/topics"]});
      client.setQueryData(["account/topics"],(old:typeof data)=>old&&{
        ...old,[field]:enabled?old[field]|bit:old[field]&~bit
      });
    }catch(err){
      notify((err as Error).message);
      void refetch();
    }finally{
      setPending(p=>{const next={...p};delete next[key];return next;});
    }
  }
  if(isError)return <button onClick={()=>refetch()}>Retry preferences</button>;
  if(!data)return <div className="skeleton"/>;
  return <section className="topicChoices">
    <h3>Choose your notifications</h3>
    <p>Publication changes follow linked editions. Your personal reading status stays the same. The yearly recap covers January through December.</p>
    <div className="topicMatrix">
      <strong>Send me</strong><strong>Gmail</strong><strong>Telegram</strong>
      {topics.map(([bit,label])=><div className="topicLine" key={bit}>
        <span>{label}</span>
        {(["mail","chat"] as const).map(channel=>
          <label key={channel}><input type="checkbox" role="switch" aria-label={label+" via "+(channel==="mail"?"Gmail":"Telegram")} aria-busy={channel+bit in pending}
            checked={pending[channel+bit]??!!(data[channel==="mail"?"mail_topics":"chat_topics"]&bit)}
            disabled={channel+bit in pending||(channel==="mail"&&!email&&!(data.mail_topics&bit))}
            onChange={e=>change(channel,bit,e.target.checked)}/></label>)}
      </div>)}
    </div>
    <small>Choose chapter lists under Gmail and Telegram. Chat preferences apply to both linked chats. Paused chats stay silent.</small>
  </section>
}
