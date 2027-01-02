import { useEffect, useState, type CSSProperties } from "react";
import { save, useData, useUI, notify } from "./api";

type Art = { content?:string|null; x:number; y:number; shade:number };
const bundled:Art={content:null,x:50,y:50,shade:20};
function styleFor(art:Art|undefined):CSSProperties|undefined {
  if(!art?.content||!/^[/+a-zA-Z0-9]+=*$/.test(art.content))return;
  const shade="rgba(3,5,15,"+art.shade/100+")";
  return {
    backgroundImage:'linear-gradient(90deg,#070714dd,transparent 80%),linear-gradient('+shade+','+shade+'),url(data:image/jpeg;base64,'+art.content+'),url(/dusk.webp)',
    backgroundSize:"cover",backgroundPosition:art.x+"% "+art.y+"%"
  }
}
export function useBackground(surface:"dashboard"|"login"){
  const [small,set]=useState(()=>matchMedia("(max-width:720px)").matches);
  useEffect(()=>{
    const media=matchMedia("(max-width:720px)");
    const choose=()=>set(media.matches);
    media.addEventListener("change",choose);
    return ()=>media.removeEventListener("change",choose);
  },[]);
  return styleFor(useData<Art>("background/"+surface+"/"+(small?"mobile":"desktop")).data);
}
async function resize(file:File){
  if(!/^image\/(jpeg|png|webp)$/.test(file.type)||file.size>12000000)throw Error();
  const img=await createImageBitmap(file);
  try{
    const canvas=document.createElement("canvas");
    for(const size of [2400,1920,1440,1080]){
      const ratio=Math.min(1,size/Math.max(img.width,img.height),Math.sqrt(3950000/(img.width*img.height)));
      canvas.width=Math.floor(img.width*ratio);
      canvas.height=Math.floor(img.height*ratio);
      if(Math.min(canvas.width,canvas.height)<120)throw Error();
      canvas.getContext("2d")!.drawImage(img,0,0,canvas.width,canvas.height);
      const content=canvas.toDataURL("image/jpeg",.89).split(",")[1];
      if(content?.length<940000)return content;
    }
    throw Error();
  }finally{img.close()}
}
function Editor({path,login}:{path:string;login:boolean}){
  const current=useData<Art>(path),previous=useData<Art>("admin/"+path);
  const [draft,set]=useState<Art>(),[loading,wait]=useState(false);
  const busy=useUI(s=>s.saving)||loading;
  const art=draft||current.data;
  if(!art)return <p>{current.error?.message||"Loading artwork…"}</p>
  async function upload(file:File){
    wait(true);
    try{set({...bundled,content:await resize(file)})}
    catch{notify("Choose a smaller JPEG, PNG or WebP with both sides at least 120 pixels.")}
    finally{wait(false)}
  }
  return <fieldset className="stack" disabled={busy} style={{maxWidth:"100%",minWidth:0,border:0,padding:0}}>
    <div className="hero" style={{...styleFor(art),minHeight:0,width:path.endsWith("mobile")?"min(260px,100%)":"100%",aspectRatio:path.endsWith("mobile")?"3/4":login?"16/9":"4/1"}}>
      <h2>{login?"Sign in":"Welcome back"}</h2>
      <small>{art.content?"Custom artwork":"Original artwork"}</small>
    </div>
    <label>Choose artwork · up to 12 MB<input type="file" accept="image/jpeg,image/png,image/webp" onChange={e=>{
      const file=e.target.files?.[0];e.target.value="";if(file)void upload(file)
    }}/></label>
    {art.content&&(["x","y","shade"] as const).map(k=><label key={k}>
      {{x:"Horizontal focus",y:"Vertical focus",shade:"Darkness"}[k]} · {art[k]}%
      <input type="range" min="0" max={k==="shade"?90:100} value={art[k]} onChange={e=>set({...art,[k]:+e.target.value})}/>
    </label>)}
    <div className="row wrap">
      {previous.data?.content&&<button onClick={()=>set(previous.data)}>Preview previous</button>}
      {art.content&&<button onClick={()=>set(bundled)}>Reset to original</button>}
      {draft&&<><button onClick={()=>set(undefined)}>Discard</button>
        <button className="primary" onClick={async()=>{if(await save("admin/"+path,draft,"PUT"))set(undefined)}}>{login?"Publish login background":"Save dashboard"}</button></>}
    </div>
    <small>{login?"Login artwork is visible before sign-in.":"Dashboard artwork is visible to signed-in readers."} One previous version stays available to admins.</small>
  </fieldset>
}
export function Appearance(){
  const [surface,choose]=useState("dashboard"),[variant,change]=useState("desktop");
  const path="background/"+surface+"/"+variant;
  return <section className="panel stack"><h2>Appearance</h2>
    <div className="row wrap">
      <label>Page<select value={surface} onChange={e=>choose(e.target.value)}><option value="dashboard">Dashboard</option><option value="login">Login</option></select></label>
      <label>Layout<select value={variant} onChange={e=>change(e.target.value)}><option value="desktop">Desktop</option><option value="mobile">Mobile</option></select></label>
    </div>
    <Editor key={path} path={path} login={surface==="login"}/>
  </section>
}
