import {ArrowDown,ArrowUp,ChevronsUpDown} from "lucide-react";

export const libraryOrders=["Newest","Title","Rating","Chapter","Published chapters","Last read","Modified"];
export function QuickSort({label,order,asc,options=libraryOrders,change}:{
  label:string;order:string;asc:boolean;options?:string[];change:(order:string,asc:boolean)=>void
}){
  const Arrow=asc?ArrowUp:ArrowDown;
  return <div className="quickSort">
    <select aria-label={label} value={order} onChange={e=>change(e.target.value,e.target.value==="Title")}>
      {options.map(o=><option value={o} key={o}>{o==="Newest"?"Date added":o||"Default order"}</option>)}
    </select>
    <button type="button" title={asc?"Ascending · switch to descending":"Descending · switch to ascending"}
      disabled={!order} aria-label={asc?"Sort descending":"Sort ascending"} onClick={()=>change(order,!asc)}>
      {order?<Arrow size={17}/>:<ChevronsUpDown size={17}/>}
    </button>
  </div>
}

export function Jump({page,pages,go,scroll=true,max=2147483647}:{page:number;pages?:number;scroll?:boolean;max?:number;go:(next:number)=>void}){
  const jump=(next:number)=>{if(next!==page&&next>=1&&next<=(pages??max)){
    go(next);if(scroll)window.scrollTo(0,0);
  }};
  return pages&&pages<=200?<select className="jump" aria-label="Jump to page" value={page}
    onChange={e=>jump(Number(e.target.value))}>
    {Array.from({length:pages},(_,i)=><option key={i} value={i+1}>{i+1} / {pages}</option>)}
  </select>:<form key={page} className="jumpForm" onSubmit={e=>{
    e.preventDefault();jump(Number(new FormData(e.currentTarget).get("page")));
  }}>
    <input name="page" type="number" className="jump" aria-label="Jump to page" min={1} max={pages??max}
      inputMode="numeric" required defaultValue={page} onFocus={e=>e.target.select()}/>
    {pages&&<small>/{pages}</small>}<button>Go</button>
  </form>;
}
