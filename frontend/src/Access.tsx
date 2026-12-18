import {useState} from "react";
import {save, useData} from "./api";
import {ShieldCheck, KeyRound, Activity, Mail} from "lucide-react";

type Options = {mode:string; email:boolean};
const useOptions=()=>useData<Options>("access/options").data;
function Field({label,value,set,secret=false}:{label:string;value:string;set:(s:string)=>void;secret?:boolean}){
  return <label>{label}<input type={secret?"password":"text"} autoComplete={secret?"new-password":"off"} spellCheck={false} value={value} onChange={e=>set(e.target.value)}/></label>
}
export function SignInHelp(){
  const state=useOptions();
  const [email,e]=useState(""), [username,u]=useState(""), [password,p]=useState(""), [code,c]=useState(""), [purpose,m]=useState("reset");
  if(!state?.email)return null;
  return <details><summary>Forgot your password? {state.mode!=="closed"&&"· Join"}</summary>
    <div className="stack" onKeyDown={event=>{if(event.key==="Enter"&&event.target instanceof HTMLInputElement)event.preventDefault()}}>
      <select aria-label="Account help" value={purpose} onChange={event=>m(event.target.value)}>
        <option value="reset">Reset password</option>
        {state.mode!=="closed"&&<option value={state.mode==="invite"?"invite":"register"}>{state.mode==="invite"?"Use invitation":"Create account"}</option>}
      </select>
      {purpose!=="invite"&&<><Field label="Email address" value={email} set={e}/>
        <button type="button" onClick={()=>save("access/request",{purpose,email},"POST","If eligible, check your inbox for a 20-minute code.")}>Send code</button></>}
      <Field label="Code from email" value={code} set={c}/>
      {purpose!=="reset"&&<Field label="Permanent username" value={username} set={u}/>}
      <Field label="New password · 14+ characters" secret value={password} set={p}/>
      <button type="button" onClick={async()=>{if(await save("access/complete",{purpose,username,password,code:code.trim()},"POST","Ready to sign in"))location.reload()}}>Verify and save</button>
    </div>
  </details>
}
export function AccountSecurity(){
  const state=useOptions(), me=useData<{email_chapters:string;email_general:number;email_retry?:string;verified_email?:string;role:string;username:string}>("me").data;
  const [email,e]=useState(""),[username,u]=useState(""),[password,p]=useState(""),[code,c]=useState("");
  const verified=!!me?.verified_email, chapters=me?.email_chapters||"off", general=!!me?.email_general;
  return <><section className="panel stack" id="security">
    <h2 className="row"><KeyRound/> Account security</h2>
    <small>@{me?.username} · Permanent username · {me?.verified_email||"No verified email"}</small>
    {state?.email?<details><summary>Verify or replace your Gmail</summary><div className="stack">
      <Field label="Current password" value={password} set={p} secret/>
      <small>Each account has one verified Gmail. Dots and + labels refer to the same inbox. Replacing your address switches off optional emails until you choose them again.</small>
      <Field label="New Gmail address" value={email} set={e}/>
      <button onClick={()=>save("account/email",{email,password},"POST","Check the new address for a verification code.")}>Send code</button>
      <Field label="20-minute code" value={code} set={c}/>
      <button disabled={!code.trim()} onClick={async()=>{if(await save("account/email",{code:code.trim(),password})) {p("");c("");}}}>Verify address</button>
    </div></details>:<small>Email verification is unavailable. Contact the administrator for access help.</small>}
    </section>
    <section id="delivery" className="panel stack">
      <div className="row wrap between"><h2 className="row"><Mail/> Notes from Lily</h2>
        <small className="deliveryBadge">{verified?(general||chapters!=="off"?"Email updates on":"Email updates off"):"Verification needed"}</small>
      </div>
      <p>{verified?"I’ll gather new items into a single email when the library is awake.":"Verify your Gmail in Account security to receive updates."}</p>
      <label className="mailControl"><span>Replies &amp; account activity<small>General notices from your inbox</small></span>
        <input type="checkbox" role="switch" checked={general} disabled={!verified||(!state?.email&&!general)}
          onChange={e=>save("account/delivery",{general:e.target.checked,chapters})}/></label>
      <label>New chapter emails
        <select value={chapters} disabled={!verified||(!state?.email&&chapters==="off")}
          onChange={e=>save("account/delivery",{general,chapters:e.target.value})}>
          <option value="off">Off</option><option value="favorites">Favorites</option>
          <option value="tracked">Use Lily’s release alert lists</option><option value="library">Full library</option>
        </select>
      </label>
      {chapters==="tracked"&&<small>Choose lists under Telegram. If release alerts are off, no chapter emails will arrive.</small>}
      {me?.email_retry&&<small>Delivery paused. Lily will retry after {new Date(me.email_retry).toLocaleString()}.</small>}
      {!state?.email&&verified&&(general||chapters!=="off")&&<button onClick={()=>save("account/delivery",{general:false,chapters:"off"})}>Disable all notification emails</button>}
      <small>These choices apply to future updates. Verification and recovery messages are separate.</small>
    </section>
    <section className="panel stack settingsDanger"><details onToggle={()=>p("")}><summary className="danger">Danger zone · Delete account</summary>
      {me?.role==="ADMIN"?<p>The administrator account is protected to prevent lockout.</p>:<div className="stack">
        <p>Permanently erase your library, profile, comments and connections. Encrypted recovery copies remain until rotated.</p>
        <Field label="Confirm username" value={username} set={u}/>
        <Field label="Current password" value={password} set={p} secret/>
        <button className="danger" disabled={username!==me?.username||!password} onClick={async()=>{
          if(confirm("Permanently delete your account and library?")&&await save("account/delete",{password,username},"POST",""))location.replace("/")
        }}>Delete my account</button>
      </div>}
    </details>
  </section></>
}
export function StaffPanel(){
  const {data}=useData<{bits:number;rows:{id:number;username:string;body:string}[]}>("staff");
  return <section className="panel stack"><h2 className="row"><ShieldCheck/> Moderator panel</h2>
    <small>Reported comments · Oldest first</small>
    {data?.rows.length===0&&<p>No reports waiting.</p>}
    {data?.rows.map(r=><article className="stack" key={r.id}>
      <b>@{r.username}</b><p>{r.body}</p><div className="row wrap">
      {["resolve","remove","mute"].map((action,i)=>!!(data.bits&(1<<i))&&<button key={action} onClick={()=>{
        if(action==="resolve"||confirm(action==="remove"?"Remove this comment?":"Mute this reader until an administrator restores posting?"))save("staff/"+r.id+"/"+action)
      }}>{["Dismiss report","Remove comment","Mute reader"][i]}</button>)}</div>
    </article>)}
  </section>
}
type Person={id:number;username:string;role:string;permissions:number;tier:string;last_login?:string};
function Grant({person}:{person:Person}){
  const [g,set]=useState(person);
  return <article className="panel stack">
    <b>@{person.username}</b><small>Last login · {person.last_login?new Date(person.last_login).toLocaleString():"Never"}</small>
    <div className="row wrap">
      <label>Access<select value={g.role} onChange={e=>set({...g,role:e.target.value})}><option value="READER">Reader</option><option value="MODERATOR">Moderator</option></select></label>
      <label>Future plan<select value={g.tier} onChange={e=>set({...g,tier:e.target.value})}><option>FREE</option><option>PREMIUM</option></select></label>
    </div>
    {g.role==="MODERATOR"&&<><small>Can review and dismiss reports</small>{[2,4].map(bit=><label key={bit} className="row"><input style={{width:"auto"}} type="checkbox" checked={!!(g.permissions&bit)} onChange={()=>set({...g,permissions:g.permissions^bit})}/>{bit===2?"Remove reported comments":"Mute reported readers"}</label>)}</>}
    <button onClick={()=>confirm("Apply access changes? This signs the user out and disconnects Lily.")&&save("admin/grant/"+g.id,{role:g.role,tier:g.tier,permissions:g.permissions})}>Apply access</button>
  </article>
}
type Ops={batches:{state:string;total:number;failures:number}[];requests:number;errors:number;meanMs:number;heap:number;maxHeap:number;jobs:number;mailFailures:number;people:Person[];events:{actor_id:number;action:string;flag_id:number;created:string}[]};
export function AdminConsole(){
  const [open,toggle]=useState(false),[email,set]=useState("");
  const state=useOptions(), {data:d,refetch}=useData<Ops>("admin/operations",undefined,open);
  const providers=useData<Record<string,number>>("admin/providers",undefined,open);
  return <details className="panel" onToggle={event=>toggle(event.currentTarget.open)}>
    <summary>Registration, permissions &amp; service health</summary>
    {open&&<div className="stack">
      <h3>Registration</h3>
      <label>Who can join<select value={state?.mode||"closed"} onChange={e=>confirm("Change registration and expire outstanding invitations?")&&save("admin/access",{purpose:e.target.value})}>
        <option value="closed">Closed</option><option disabled={!state?.email} value="invite">Invitation only</option><option disabled={!state?.email} value="public">Public</option>
      </select></label>
      {!state?.email&&<small>Configure email before opening registration.</small>}
      {state?.mode==="invite"&&<><Field label="Invite by email" value={email} set={set}/><button onClick={()=>save("admin/access",{purpose:"invite",email})}>Send invitation</button></>}
      <StaffPanel/>
      <h3>Access levels</h3><small>Plan labels are reserved for future features. Billing and ads are off.</small>
      {d?.people.filter(p=>p.role!=="ADMIN").map(p=><Grant key={[p.id,p.role,p.tier,p.permissions].join("-")} person={p}/>)}
      <h3 className="row"><Activity/> Service since restart</h3>
      {d&&<><p>{d.heap} / {d.maxHeap} MiB heap · {d.requests} API calls · {d.errors} server errors · {d.meanMs} ms average</p>
      <small>{d.jobs} import jobs on file · {d.mailFailures} mail errors since restart</small>
      {d.batches.map(b=><small key={b.state}>{b.state} · {b.total} jobs · {b.failures} failed rows</small>)}
      <h3>External fetch attempts</h3>
      {Object.entries(providers.data||{}).map(([name,n])=><small key={name}>{name} · {n}</small>)}
      {!Object.keys(providers.data||{}).length&&<small>No requests recorded yet</small>}
      <button onClick={()=>{refetch();providers.refetch()}}>Refresh health</button>
      <h3>Recent moderation</h3>{d.events.map((v,i)=><small key={i}>Staff #{v.actor_id} · {v.action} · Report #{v.flag_id} · {new Date(v.created).toLocaleString()}</small>)}</>}
    </div>}
  </details>
}
