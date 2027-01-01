import {CodeBoxes} from "./CodeBoxes";
import {ReaderDelivery} from "./Delivery";
import {stampAt} from "./clock";
import { PasswordField } from "./PasswordField";
import {ChartSettings} from "./Appearance";
import {passwordHint,passwordIssue} from "./password";
import {useEffect,useState} from "react";
import {save, useData, notify} from "./api";
import {ShieldCheck, KeyRound, Activity, Mail} from "lucide-react";

type Options = {mode:string; email:boolean; full:boolean;codeSeconds?:number;resendSeconds?:number};
const useOptions=()=>useData<Options>("access/options").data;
function Field({label,value,set,secret=false}:{label:string;value:string;set:(s:string)=>void;secret?:boolean}){
  return <label>{label}<input type={secret?"password":"text"} autoComplete={secret?"new-password":"off"} spellCheck={false} value={value} onChange={e=>set(e.target.value)}/></label>
}
function useCode(ttl=1200,delay=120){
  const [expires,setExpiry]=useState(0),[now,tick]=useState(Date.now),[busy,wait]=useState(false);
  useEffect(()=>{
    if(!expires)return;
    const interval=setInterval(()=>{tick(Date.now());if(Date.now()>=expires)clearInterval(interval)},1000);
    return ()=>clearInterval(interval);
  },[expires]);
  async function send(path:string,body:object,message:string){
    if(busy)return false;
    wait(true);
    try{
      if(!await save(path,body,"POST",message))return false;
      tick(Date.now());setExpiry(Date.now()+ttl*1000);return true;
    }finally{wait(false)}
  }
  const left=Math.max(0,Math.ceil((expires-now)/1000));
  const cooldown=Math.max(0,left-ttl+delay);
  return {busy,send,clear:()=>setExpiry(0),sent:!!expires,expired:!!expires&&!left,cooldown,
    timer:left?Math.floor(left/60)+":"+String(left%60).padStart(2,"0"):"Expired"};
}
function Code({clock,code,set,resend,email}:{email?:string;clock:ReturnType<typeof useCode>;code:string;set:(s:string)=>void;resend:()=>void}){
  return <div className="codeBlock">
    {email?<CodeBoxes value={code} set={set} email={email} disabled={clock.busy||clock.expired}/>:<label>Verification code<input autoCapitalize="none" autoComplete="one-time-code" spellCheck={false} required
      placeholder="Enter the code from your email" value={code} onChange={e=>set(e.target.value)}/></label>}
    {clock.sent&&<small>Check your Gmail inbox and Spam folder for the latest email.</small>}
    {clock.sent&&<div className="row between wrap"><small>{clock.expired?"Code expired":"Expires in "+clock.timer}</small>
      <button type="button" disabled={clock.busy||!!clock.cooldown} onClick={resend}>
        {clock.busy?"Sending…":clock.cooldown?"Resend in "+clock.cooldown+"s":"Resend code"}</button></div>}
  </div>
}
export function SignInHelp({screen,show}:{screen:string;show:(s:string)=>void}){
  const state=useOptions();
  if(screen!=="login")return <AccessSteps key={screen} purpose={screen} back={()=>show("login")}/>;
  const invite=state?.mode==="invite";
  return <div className="accessActions">
    <button onClick={()=>state?.email?show("reset"):notify("Email recovery is unavailable. Contact your administrator.")}>Forgot your password?</button>
    {state&&state.mode!=="closed"?<button className="join" onClick={()=>{
      if(state.full)return notify("Account limit reached. Please try again later.");
      if(!state.email)return notify("Email is unavailable. Please try again later.");
      show(invite?"invite":"register");
    }}>{invite?"Use invitation":"Create account"}</button>:state&&<small>Registration is closed. Ask your administrator for access.</small>}
  </div>
}
function AccessSteps({purpose,back}:{purpose:string;back:()=>void}){
  const state=useOptions();
  const reset=purpose==="reset",invite=purpose==="invite";
  const [email,e]=useState(""),[username,u]=useState(""),[password,p]=useState(""),[code,c]=useState("");
  const [displayName,d]=useState(""),[skipBinding,skip]=useState(false),[step,next]=useState(false),[busy,wait]=useState(false);
  const clock=useCode(state?.codeSeconds??300,state?.resendSeconds??60);
  async function send(){
    if(await clock.send("access/request",{purpose,email:email.trim()},"If eligible, you’ll receive a code by email. Check your spam folder too.")){
      c("");next(true);
    }
  }
  return <form className="stack authStep" onSubmit={async ev=>{
    ev.preventDefault();
    if(busy||clock.busy)return;
    if((!reset||step)&&passwordIssue(password))return notify(passwordIssue(password));
    if(!step){
      if(invite||clock.cooldown)next(true);else await send();
      return;
    }
    wait(true);
    try{
      if(await save("access/complete",{purpose,username,password,displayName,skipBinding,email:invite?undefined:email.trim(),code:code.trim()},"POST",reset?"Password updated. Sign in again.":"Your library is ready. Sign in with your username."))back();
    }finally{wait(false)}
  }}>
    <div><small className="stepLabel">{reset?"ACCOUNT RECOVERY":invite?"PRIVATE INVITATION":"JOIN GLYPHARYN"} · {step?"2":"1"} / 2</small>
      <h1>{step?(reset?"Choose a new password":"Your reader profile"):(reset?"Forgot your password?":invite?"Use invitation":"Create account")}</h1>
      <p>{step?(reset?"This signs you out on all devices and disconnects Lily on Telegram.":"Your username is for sign-in. You can change your display name anytime."):
        reset?"We’ll send a private code to your verified Gmail.":invite?"Use the code your administrator sent you.":"Start with a Gmail address and a password."}</p></div>
    {!step&&!invite&&<label>Gmail address<input type="email" autoComplete="email" required value={email} onChange={ev=>{clock.clear();c("");e(ev.target.value)}}/></label>}
    {((!step&&invite)||(step&&!invite))&&<Code email={invite?undefined:email} clock={clock} code={code} set={c} resend={send}/>}
    {((!step&&!reset)||(step&&reset))&&<><PasswordField label={reset?"New password":"Password"} autoComplete="new-password" required minLength={8} value={password} onChange={ev=>p(ev.target.value)}/><small>{passwordHint}</small></>}
    {step&&!reset&&<>
      <label>Username<input required autoCapitalize="none" autoComplete="username" maxLength={40} value={username} onChange={ev=>u(ev.target.value)}/><small>3–40 letters, digits, dots, dashes or underscores. Start with a letter or digit.</small></label>
      <label>Display name<input required maxLength={70} value={displayName} onChange={ev=>d(ev.target.value)}/></label>
      {invite&&<label className="row"><input style={{width:"auto"}} type="checkbox" checked={skipBinding} onChange={ev=>skip(ev.target.checked)}/>Skip linking Gmail. Email recovery will be unavailable.</label>}
    </>}
    <button className="primary" disabled={clock.busy||busy||(step&&clock.expired)}>{clock.busy?"Sending…":busy?"Saving…":step?(reset?"Reset password":"Create account"):invite||clock.cooldown?"Continue":"Send verification code"}</button>
    {step&&<button type="button" disabled={busy||clock.busy} onClick={()=>next(false)}>Back to step 1</button>}
    <button type="button" disabled={busy||clock.busy} onClick={back}>Back to sign in</button>
  </form>
}
import { Profile } from "./controls";
import {NotificationTopics} from "./CalendarBoards";
export function AccountSecurity(){
  const [profile,showProfile]=useState(false);
  const state=useOptions(), me=useData<{email_chapters:string;email_general:number;email_retry?:string;verified_email?:string;role:string;username:string}>("me").data;
  const [email,e]=useState(""),[username,u]=useState(""),[password,p]=useState(""),[code,c]=useState("");
  const clock=useCode();
  const [hasCode,setHasCode]=useState(false);
  const [deletePassword,setDeletePassword]=useState("");
  async function send(){
    if(await clock.send("account/email",{email:email.trim(),password},"Verification email sent. Check your Gmail inbox."))c("");
  }
  const verified=!!me?.verified_email, chapters=me?.email_chapters||"off", general=!!me?.email_general;
  const delivery=useData<{mail_topics:number;revision:number}>("account/topics").data;
  const extraMail=delivery?.mail_topics, expectedRevision=delivery?.revision;
  return <><section className="panel stack" id="security">
    <h2 className="row"><KeyRound/> Account security</h2>
    <small>@{me?.username} · Only an admin can change your username</small>
    <button className="profileJump" aria-expanded={profile} aria-controls="accountProfile" onClick={()=>{
      showProfile(!profile);
      if(!profile) requestAnimationFrame(()=>{
        const panel=document.getElementById("accountProfile");
        (panel?.querySelector<HTMLElement>("input:not([disabled])")||panel)?.focus({preventScroll:true});
        panel?.scrollIntoView({block:"start",behavior:matchMedia("(prefers-reduced-motion: reduce)").matches?"instant":"smooth"});
      });
    }}>{profile?"Hide profile":"Profile & password →"}</button>
    <div hidden={!profile} id="accountProfile" tabIndex={-1}>{profile&&<Profile embedded/>}</div>
    <div id="gmail" className="stack gmailBox">
    <div className="row between wrap"><h2 className="row"><Mail/> Gmail</h2><small className="deliveryBadge">{verified?"Verified":"Not connected"}</small></div>
    {verified?<><strong>{me?.verified_email}</strong><small>Used for password recovery and the email updates you choose.</small>
      <Disconnect email={me!.verified_email!} after={()=>{p("");e("");c("");clock.clear();setHasCode(false)}}/></>:<small>Connect Gmail to recover your password and get updates.</small>}
    {state?.email?<details onToggle={ev=>{if(!ev.currentTarget.open)p("")}}><summary>Verify or replace your Gmail</summary><div className="stack">
      <PasswordField label="Current account password" autoComplete="current-password" value={password} onChange={ev=>p(ev.target.value)}/>
      <small>You can link one Gmail address per account. Adding dots or a + tag still counts as the same address. Changing it turns off optional emails until you switch them back on.</small>
      <label>New Gmail address<input type="email" autoComplete="email" autoCapitalize="none" spellCheck={false}
        disabled={clock.busy} value={email} onChange={ev=>{e(ev.target.value);c("");clock.clear();setHasCode(false)}}/></label>
      {!clock.sent&&<small>We’ll email a code to this address. You won’t receive it in Telegram.</small>}
      {!clock.sent&&<button className="primary" disabled={clock.busy||!email.trim()||!password} onClick={send}>{clock.busy?"Sending…":"Send verification code"}</button>}
      {!clock.sent&&!hasCode&&<button disabled={!email.trim()||clock.busy} onClick={()=>setHasCode(true)}>I already have an email code</button>}
      {(clock.sent||hasCode)&&<>
      <Code clock={clock} code={code} set={c} resend={send}/>
      <button className="primary" disabled={clock.busy||clock.expired||!code.trim()||!password||!email.trim()} onClick={async()=>{if(await save("account/email",{email:email.trim(),code:code.trim(),password},"POST","Gmail verified")) {p("");c("");e("");clock.clear();setHasCode(false)}}}>Verify address</button>
      </>}
    </div></details>:<small>Email verification is unavailable. Contact the administrator for access help.</small>}</div>
    </section>
    <section id="delivery" className="panel stack">
      <div className="row wrap between"><h2 className="row"><Mail/> Lily’s updates</h2>
        <small className="deliveryBadge">{verified?(general||extraMail||chapters!=="off"?"Email updates on":"Email updates off"):"Verification needed"}</small>
      </div>
      <p>{verified?"We’ll group new activity into one email. Delivery may take a little while.":"Verify your Gmail above to receive updates."}</p>
      <label className="mailControl"><span>Account activity<small>General notices from your inbox</small></span>
        <input type="checkbox" role="switch" checked={!!state?.email&&verified&&general} disabled={!verified||!state?.email||expectedRevision==null}
          onChange={e=>save("account/delivery",{expectedRevision,general:e.target.checked,chapters})}/></label>
      <label>New chapter emails
        <select value={verified&&state?.email?chapters:"off"} disabled={!verified||!state?.email||expectedRevision==null}
          onChange={e=>save("account/delivery",{expectedRevision,general,chapters:e.target.value})}>
          <option value="off">Off</option>{chapters==="favorites"&&<option value="favorites">Favorites · existing email list</option>}
          <option value="tracked">Use shared chapter lists</option>{chapters==="library"&&<option value="library">Full library · existing email list</option>}
        </select>
      </label>
      {chapters==="tracked"&&<small>Choose Release notifications under Telegram, even without a linked chat. If release alerts are off, no chapter emails will arrive.</small>}
      {me?.email_retry&&<small>Delivery paused. Lily will retry after {stampAt(me.email_retry)}.</small>}
      {!state?.email&&verified&&(general||chapters!=="off")&&<button onClick={()=>save("account/delivery",{expectedRevision,general:false,chapters:"off"})}>Disable chapter and account emails</button>}
      <NotificationTopics email={verified&&!!state?.email}/>
      <ReaderDelivery/>
      <small>You’ll still get verification and password reset emails when you request them.</small>
    </section>
    <section className="panel stack settingsDanger"><details onToggle={()=>setDeletePassword("")}><summary className="danger">Danger zone · Delete account</summary>
      {me?.role==="ADMIN"?<p>You can’t delete this account because the library needs an administrator.</p>:<div className="stack">
        <p>Permanently erase your library, profile, comments and connections. The administrator keeps your username, signup method and signup and deletion times. Encrypted backups may retain earlier data until replaced.</p>
        <Field label="Confirm username" value={username} set={u}/>
        <Field label="Current password" value={deletePassword} set={setDeletePassword} secret/>
        <button className="danger" disabled={username!==me?.username||!deletePassword} onClick={async()=>{
          if(confirm("Permanently delete your account and library?")&&await save("account/delete",{password:deletePassword,username},"POST",""))location.replace("/")
        }}>Delete my account</button>
      </div>}
    </details>
  </section></>
}
export function StaffPanel(){
  const {data}=useData<{bits:number;rows:{id:number;username:string;body:string}[]}>("staff");
  return <section id="moderation" className="panel stack"><h2 className="row"><ShieldCheck/> Moderator panel</h2>
    <ChartSettings/>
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
    <b>@{person.username}</b><small>Last login · {person.last_login?stampAt(person.last_login):"Never"}</small>
    <div className="row wrap">
      <label>Access<select value={g.role} onChange={e=>set({...g,role:e.target.value})}><option value="READER">Reader</option><option value="MODERATOR">Moderator</option></select></label>
      <label>Future plan<select value={g.tier} onChange={e=>set({...g,tier:e.target.value})}><option>FREE</option><option>PREMIUM</option></select></label>
    </div>
    {g.role==="MODERATOR"&&<><small>Can review and dismiss reports</small>{[2,4].map(bit=><label key={bit} className="row"><input style={{width:"auto"}} type="checkbox" checked={!!(g.permissions&bit)} onChange={()=>set({...g,permissions:g.permissions^bit})}/>{bit===2?"Remove reported comments":"Mute reported readers"}</label>)}</>}
    <details><summary>Change sign-in name</summary>
      <Field label="New sign-in name" value={g.username} set={username=>set({...g,username})}/>
      <button disabled={g.username===person.username} onClick={()=>confirm("Rename this account and end its sessions?")&&save("admin/username/"+g.id,{username:g.username})}>Rename reader</button>
    </details>
    <button onClick={()=>confirm("Apply access changes? This signs the user out and disconnects Lily.")&&save("admin/grant/"+g.id,{role:g.role,tier:g.tier,permissions:g.permissions})}>Apply access</button>
  </article>
}
type Ops={batches:{state:string;total:number;failures:number}[];requests:number;errors:number;meanMs:number;heap:number;maxHeap:number;jobs:number;mailFailures:number;people:Person[];events:{actor_id:number;action:string;flag_id:number;created:string}[]};
export function AdminConsole(){
  const [open,toggle]=useState(false),[email,set]=useState("");
  const state=useOptions(), {data:d,refetch}=useData<Ops>("admin/operations",undefined,open);
  const providers=useData<Record<string,number>>("admin/providers",undefined,open);
  return <details id="adminConsole" className="panel" onToggle={event=>toggle(event.currentTarget.open)}>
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
      {d?.people.filter(p=>p.role!=="ADMIN").map(p=><Grant key={[p.id,p.username,p.role,p.tier,p.permissions].join("-")} person={p}/>)}
      <h3 className="row"><Activity/> Service since restart</h3>
      {d&&<><p>{d.heap} / {d.maxHeap} MB heap · {d.requests} API calls · {d.errors} server errors · {d.meanMs} ms average</p>
      <small>{d.jobs} import jobs on file · {d.mailFailures} mail errors since restart</small>
      {d.batches.map(b=><small key={b.state}>{b.state} · {b.total} jobs · {b.failures} failed rows</small>)}
      <h3>External fetch attempts</h3>
      {Object.entries(providers.data||{}).map(([name,n])=><small key={name}>{name} · {n}</small>)}
      {!Object.keys(providers.data||{}).length&&<small>No requests recorded yet</small>}
      <button onClick={()=>{refetch();providers.refetch()}}>Refresh health</button>
      <h3>Recent moderation</h3>{d.events.map((v,i)=><small key={i}>Staff #{v.actor_id} · {v.action} · Report #{v.flag_id} · {stampAt(v.created)}</small>)}</>}
    </div>}
  </details>
}

export function Disconnect({email,id,after}:{email:string;id?:number;after?:()=>void}){
  const [password,set]=useState("");
  return <details onToggle={e=>{if(!e.currentTarget.open)set("")}}><summary className="danger">Unlink Gmail</summary>
    <div className="stack">
      <p>Email updates and password recovery will stop. The library and password stay unchanged.</p>
      <PasswordField label={id?"Your administrator password":"Confirm your password"} autoComplete="current-password" value={password} onChange={e=>set(e.target.value)}/>
      <button className="danger" disabled={!password} onClick={async()=>{
        if(confirm("Unlink "+email+"?")&&await save(id?"admin/gmail/"+id+"/unlink":"account/email/unlink",{email,password},"POST","Gmail disconnected")){
          set("");after?.()
        }
      }}>Confirm unlink</button>
    </div>
  </details>
}
