import {useEffect,useRef} from "react";

export function CodeBoxes({value,set,email,disabled}:{value:string;set:(v:string)=>void;email:string;disabled:boolean}){
  const inputs=useRef<(HTMLInputElement|null)[]>([]);
  const digits=value.padEnd(8," ").split("");
  useEffect(()=>{if(!value&&!disabled)inputs.current[0]?.focus()},[value,disabled]);
  function enter(index:number,raw:string){
    const text=raw.toUpperCase().replace(/[\s-]/g,"");
    if(!/^[A-HJ-NP-Z2-9]{0,8}$/.test(text))return;
    if(text.length===8)index=0;
    const chars=text||" ";
    digits.splice(index,chars.length,...chars);
    set(digits.slice(0,8).join("").trimEnd());
    inputs.current[Math.min(7,index+text.length)]?.focus();
  }
  const [name,domain]=email.trim().split("@");
  return <div className="otpCard">
    <span id="codeTitle">Verification code</span>
    <small>{name.slice(0,1)}•••@{domain}</small>
    <div className="otpCells" role="group" aria-label="Eight characters">
      {digits.map((digit,i)=><input key={i} ref={node=>{inputs.current[i]=node}} required disabled={disabled}
        aria-label={i===0?"Verification code":"Character "+(i+1)+" of 8"}
        autoComplete={i===0?"one-time-code":"off"} autoCapitalize="characters" autoCorrect="off"
        spellCheck={false} inputMode="text" maxLength={8} data-filled={digit!==" "}
        value={digit.trim()} onFocus={e=>e.target.select()} onClick={e=>e.currentTarget.select()}
        onChange={e=>enter(i,e.target.value)}
        onPaste={e=>{e.preventDefault();enter(i,e.clipboardData.getData("text"))}}
        onKeyDown={e=>{
          if(e.key==="Backspace"){
            e.preventDefault(); enter(i&&digit===" "?i-1:i,"");
          }else if(e.key==="ArrowLeft"||e.key==="ArrowRight"){
            e.preventDefault();inputs.current[i+(e.key==="ArrowLeft"?-1:1)]?.focus();
          }
        }}/>)}
    </div>
  </div>
}
