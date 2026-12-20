import {useState} from "react";
import {Clock3} from "lucide-react";
import {useData,request,notify,client} from "./api";
import {applyZone,readerZone,browserZone,supported} from "./clock";

export function TimeZone(){
  const {data,isError,refetch}=useData<string[]>("account/time-zone");
  const [value,set]=useState(readerZone),[busy,wait]=useState(false);
  const detected=browserZone();
  async function persist(){
    if(!supported(value))return notify("Choose a time zone supported by this browser.");
    wait(true);
    try{
      const result=await request<{zone:string}>("account/time-zone","POST",{zone:value,detect:false});
      applyZone(result.zone);
      await client.invalidateQueries();
      notify("Time zone updated across your account.");
    }catch(err){notify((err as Error).message)}
    finally{wait(false)}
  }
  return <section className="panel stack" id="clock">
    <h3><Clock3 size={18}/> Time zone</h3>
    <p>Using <strong>{readerZone.replaceAll("_"," ")}</strong> for dates, analytics, Telegram and email. Your first browser sets it once. Changes apply on all your devices.</p>
    {isError?<button onClick={()=>refetch()}>Retry time zones</button>:
      <label>Account time zone<select disabled={busy||!data} value={value} onChange={e=>set(e.target.value)}>
        {[...new Set([readerZone,...(data??[])])].sort().map(z=><option key={z} value={z}>{z.replaceAll("_"," ")}</option>)}
      </select></label>}
    <div className="row wrap">
      {detected&&data?.includes(detected)&&<button disabled={busy} onClick={()=>set(detected)}>Use device · {detected.replaceAll("_"," ")}</button>}
      <button className="primary" disabled={busy||value===readerZone} onClick={persist}>Save time zone</button>
    </div>
  </section>;
}
