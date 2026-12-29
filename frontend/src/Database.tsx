import {readerZone} from "./clock";
import { useState, useEffect } from "react";
import { Database, RefreshCw, Download, ShieldCheck } from "lucide-react";
import { request,save } from "./api";
import { Button } from "./components/ui/button";

type Health = {
  online:boolean; provider:string; checked:number; schema_name:string; mysql_version:string;
  latency:number; migration:string; accounts:number; entries:number; bytes:number; records:number;
  quota:number; tables:{label:string; records:number|null; bytes:number}[];
};
type Point = {
  id:string; filename:string; actor:string; origin:string; status:string; reason:string;
  created:number; duration:number; original:number; size:number; expired:number; sha:string;
};
type Progress = {monthly:boolean;running:boolean; stage:string; configured:boolean; keep:number};
type History = {points?:Point[]; warning:string};
const root = "admin/database/";
const bytes = (n:number) => n>0 && n<10000 ? "<0.01 MB" : (n/1_000_000).toFixed(2)+" MB";
const stamp = (n:number) => n ? new Date(n).toLocaleString("en-IN",{
  timeZone:readerZone, dateStyle:"medium", timeStyle:"medium",
})+" "+readerZone : "—";
function age(n:number){
  const minutes=Math.max(0,Math.floor((Date.now()-n)/60000));
  return minutes<1?"Just now":minutes<60?minutes+" min ago":minutes<1440?
    Math.floor(minutes/60)+" hours ago":Math.floor(minutes/1440)+" days ago";
}
function Metrics({values}:{values:Record<string,string|number>}) {
  return <dl className="dbStats">{Object.entries(values).map(([label,value])=>
    <div key={label}><dt>{label}</dt><dd>{value}</dd></div>)}</dl>;
}

export function DatabasePanel(){
  const [open,setOpen]=useState(false);
  return <section id="database" className="panel databasePanel">
    <button className="row between" aria-expanded={open} onClick={()=>setOpen(!open)}>
      <span className="row"><Database/> Database &amp; Backup</span>
      <small>Admin · {open?"Hide":"View"}</small>
    </button>
    {open && <Monitor/>}
  </section>;
}

function Monitor(){
  const [health,setHealth]=useState<Health>();
  const [progress,setProgress]=useState<Progress>();
  const [log,setLog]=useState<History>();
  const [loading,setLoading]=useState(false);
  const [issue,setIssue]=useState("");
  const [refresh,reload]=useState(0);
  useEffect(()=>{
    let closed=false;
    let timer:number|undefined;
    setLoading(true);
    setIssue("");
    const failed=()=>{if(!closed)setIssue("Could not check the service. Refresh before trying another backup.")};
    async function check(){
      try{
        const job=await request<Progress>(root+"progress");
        if(closed)return;
        setProgress(job);
        if(job.running)timer=window.setTimeout(check,3000);
        else {
          const result=await request<History>(root+"history");
          if(!closed)setLog(result);
        }
      }catch{failed()}
      finally{if(!closed)setLoading(false)}
    }
    request<Health>(root+"health").then(value=>{if(!closed)setHealth(value)}).catch(failed);
    void check();
    return ()=>{closed=true;window.clearTimeout(timer)};
  },[refresh]);
  async function create(){
    if(!confirm("Back up all accounts to encrypted storage? After verification the oldest retained copy may expire."))return;
    setLoading(true);
    try{
      setProgress(await request<Progress>(root+"backup","POST"));
      reload(n=>n+1);
    }catch{
      setIssue("Start could not be confirmed. Refresh to check for a running backup.");
      setLoading(false);
    }
  }
  const points=log?.points || [];
  const available=points.filter(p=>p.status==="verified");
  const expired=points.filter(p=>p.status==="expired").length;
  const latest=available[0];
  const used=health?.quota ? Math.round(health.bytes*1000/health.quota)/10 : null;
  return <div className="stack dbBody">
    <div className="row wrap between">
      <h3>{health?.provider || "MySQL"} · {health?.online ? "Connected · "+health.latency+" ms":health?"Check failed":"Checking…"}</h3>
      <Button variant="outline" disabled={loading} onClick={()=>reload(n=>n+1)}><RefreshCw/> Refresh status</Button>
    </div>
    {health && <small>Checked {stamp(health.checked)}</small>}
    {health?.online && <>
      <div className="serviceChecks">
        <Metrics values={{"Database migration":health.migration?"Flyway V"+health.migration:"Unknown",
          "MySQL version":health.mysql_version,"Schema":health.schema_name,"Encrypted backups":progress?(progress.configured?"Configured":"Incomplete"):"Checking…",
          "Last verified copy":latest?age(latest.created+latest.duration):log?.points?"None":"Unknown"}}/>
      </div>
      <Metrics values={{"Readers":health.accounts,"Entries across all libraries":health.entries,"Tables and views":health.tables.length,
        "Est. rows":health.records.toLocaleString(),"Tables + indexes":bytes(health.bytes)}}/>
      {used!==null && <><progress max={100} value={used} aria-label="Estimated table storage compared with configured limit"/>
        <small>Tables and indexes alone account for about {used}% of the configured {bytes(health.quota)} limit. {used>=85 && "Check available space before adding data."}</small></>}
      <small>Your hosting dashboard shows total usage and remaining space. MySQL’s table estimates may exclude logs and other server storage.</small>
      <details><summary>Storage by table</summary>
        <p>Schema {health.schema_name} · InnoDB row counts and storage including indexes are estimates.</p>
        {health.tables.map(t=><div className="dbTable" key={t.label}><span>{t.label}</span>
          <small>{t.records==null?"View":t.records+" rows"}</small><b>{bytes(t.bytes)}</b></div>)}
      </details>
    </>}
    <div className="row between wrap">
      <h3 className="row"><ShieldCheck/> Recovery points</h3>
      <Button disabled={loading || !health?.online || !progress?.configured || progress.running || !!issue || !log?.points}
        onClick={create}>Create Database Backup</Button>
    </div>
    <p>All accounts · Encrypted in a private Dropbox app folder. Keep the recovery key separately.</p>
    {progress&&<label className="row"><input style={{width:"auto"}} type="checkbox" checked={progress.monthly}
      disabled={loading||(!progress.monthly&&!progress.configured)}
      onChange={async e=>{
        const enabled=e.target.checked;
        if(enabled&&!confirm("Enable monthly backups? If the 7th has passed, the first backup can run today. Only the five newest verified copies are kept."))return;
        if(await save(root+"monthly?enabled="+enabled,{}))reload(n=>n+1);
      }}/>Back up monthly on the 7th (India time)</label>}
    <small>Runs when the service is awake. Admins receive the result in their inbox and connected Telegram chats.</small>
    <div role="status">{progress?.running && <progress aria-label="Backup in progress"/>} {progress?.stage}</div>
    {issue && <p role="alert">{issue}</p>}
    {log?.warning && <p role="alert">{log.warning}</p>}
    {log?.points && <>
      <Metrics values={{"Available":available.length+" / "+progress?.keep,"Successful":available.length+expired,
        "Failed":points.filter(p=>p.status==="failed").length,"Expired":expired,
        "Retained size":bytes(available.reduce((sum,p)=>sum+p.size,0)),
        "Last success":latest?age(latest.created+latest.duration):"None"}}/>
      {latest && <p>Newest · {stamp(latest.created)}<br/>Oldest · {stamp(available[available.length-1].created)}
        <br/>Last verified · {stamp(latest.created+latest.duration)}</p>}
      {available.length>(progress?.keep||5) && <p>Retention incomplete. Check the private folder.</p>}
      {points.length ? <h3>Last attempt · {points[0].status} · {stamp(points[0].created)}</h3> : <p>No backups recorded.</p>}
      {points.map(p=><details key={p.id}>
        <summary>{stamp(p.created)} · {p.status} · {p.origin}</summary>
        <div className="stack small">
          <strong>{p.filename}</strong><small>ID · {p.id}</small>
          <p>{p.actor} · {p.duration} ms · SQL {bytes(p.original)} · Archive {bytes(p.size)}</p>
          {p.reason && <p>{p.reason}</p>}
          {p.status==="verified" || p.status==="expired" ? <>
            <small>AES-256-GCM verified · SHA-256 {p.sha}</small>
            {p.expired ? <p>Removed {stamp(p.expired)}</p> :
              <a className="row" href={"/api/"+root+"download/"+p.id} download><Download/> Download encrypted copy</a>}
          </> : <p>Verification incomplete</p>}
        </div>
      </details>)}
    </>}
  </div>;
}
