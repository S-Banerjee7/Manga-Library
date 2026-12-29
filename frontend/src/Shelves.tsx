import {AskButton} from "./Moriarty";
import {Jump,QuickSort} from "./BrowseControls";
import { useState } from "react";
import { useSearchParams } from "react-router-dom";
import { Card } from "./library";
import { Folder, Plus, Trash2 } from "lucide-react";
import { Button } from "./components/ui/button";
import { type Page, useData, useUI, save } from "./api";

export function Collections() {
  const {data, isError} = useData<Record<string,number>>("collections");
  const [params, change] = useSearchParams();
  const name = params.get("name") || "";
  return <Shelf key={name} name={name} choose={value=>change(value?{name:value}:{})}
    data={data} isError={isError} />;
}

function Shelf({name,choose,data,isError}:{name:string;choose:(name:string)=>void;data?:Record<string,number>;isError:boolean}) {
  const [editing, manage] = useState(false);
  const [order, sort] = useState("Modified"),[asc,direction]=useState(false);
  const [draft, edit] = useState("");
  const [query, search] = useState("");
  const [members, showMembers] = useState(false);
  const [page, turn] = useState(0);
  const [ids, select] = useState<number[]>([]);
  const busy = useUI(s=>s.saving);
  const size = editing ? 16 : 24;
  const filters = new URLSearchParams({name:query, shelves:!editing || members?name:"", sort:editing?"Title":order,dir:editing||asc?"asc":"desc",size:String(size),page:String(page)});
  const titles = useData<Page>("library?"+filters,undefined,!!name);
  function toggle(on:boolean) {
    manage(on); edit(""); select([]); search(""); turn(0); showMembers(false);
  }
  async function write(action:string) {
    const next = draft.trim();
    if (await save("collections",{action, name:action==="create"?next:name,next,ids},"POST",
      action==="delete"?"Collection removed. Titles kept.":action==="create"?"Collection “"+next+"” created.":action==="rename"?"Collection renamed.":"Collection updated.")) {
      if(action==="create" || action==="rename") choose(next);
      else if(action==="delete") choose("");
      else { select([]); turn(0); }
    }
  }
  if (isError) return <p>Could not load collections. Refresh to retry.</p>;
  if (!data) return <div className="skeleton"/>;
  return <div className="stack">
    <section className="panel stack shelfHome">
      <div className="row wrap between">
        <h2>Your collections <small>{Object.keys(data).length}</small></h2>
        {name&&<AskButton personal label="Suggest additions" initial="My library unread"/>}
        {name && <button onClick={()=>choose("")}>+ New collection</button>}
      </div>
      {(!name || editing) && <>
      <form className="row wrap shelfActions" onSubmit={ev=>{ev.preventDefault();void write(name?"rename":"create");}}>
        <input required maxLength={100} value={draft} onChange={e=>edit(e.target.value)}
          placeholder={name?"New name for "+name:"Weekend reads"} aria-label="Collection name" />
        <Button disabled={!draft.trim() || busy}>{!name && <Plus/>}{name?"Rename":"Create collection"}</Button>
      </form></>}
      <div className="shelfGrid">
        {Object.entries(data).map(([key,n])=>
          <div key={key} className="collectionTile"><button className="shelfChip" aria-pressed={name===key} disabled={busy} onClick={()=>{toggle(false);choose(name===key?"":key);}}>
            <Folder size={21}/><span>{key}</span><small>{n} {n===1?"title":"titles"}</small>
          </button>
          <button className="removeShelf" disabled={busy} title={"Delete "+key} aria-label={"Remove shelf "+key}
            onClick={async()=>{
              if(confirm("Delete “"+key+"”? Your library titles will stay.")&&
                await save("collections",{name:key,action:"delete",ids:[]},"POST","Collection removed. Titles kept.")&&key===name)choose("");
            }}><Trash2 size={16}/></button></div>)}
      </div>
      {!name && <p>Select a collection to see covers and track chapters. Each title can belong to several collections.</p>}
    </section>
    {name && !editing && <section className="stack shelfReading">
      <div className="row wrap between">
        <h2>{name} <small className="countChip">{data[name]??0} titles</small></h2>
        <Button onClick={()=>toggle(true)}>{data[name]?"Manage collection":"Add titles"}</Button>
      </div>
      {data[name] ? <div className="row wrap shelfActions">
        <input aria-label="Search this collection" type="search" placeholder="Search this collection…"
          value={query} onChange={ev=>{search(ev.target.value);turn(0);}} />
        <QuickSort label="Collection order" order={order} asc={asc} change={(v,a)=>{sort(v);direction(a);turn(0)}}/>
      </div> : null}
      {titles.isError ? <p>Could not load this collection.</p> : !titles.data ? <div className="skeleton"/> :
        titles.data.rows.length ? <div className="gridbooks">
          {titles.data.rows.map(e=><Card key={e.id} e={e} track />)}
        </div> : <p>{query?"No titles match your search.":"Use Add titles to choose books from your library."}</p>}
      {titles.data && titles.data.total>size && <nav aria-label="Collection pages" className="pageBar">
        <Button variant="outline" disabled={!page} onClick={()=>{turn(page-1);window.scrollTo(0,0);}}>Previous</Button>
        <Jump page={page+1} pages={Math.ceil(titles.data.total/size)} go={n=>turn(n-1)}/>
        <Button disabled={(page+1)*size>=titles.data.total} onClick={()=>{turn(page+1);window.scrollTo(0,0);}}>Next</Button>
      </nav>}
    </section>}
    {name && editing && <section className="panel stack shelfManage">
      <div className="row wrap between">
        <h2>{name} <small className="countChip">{data[name]??0} titles</small></h2>
        <Button variant="outline" disabled={busy} onClick={()=>toggle(false)}>View collection</Button>
      </div>
      <div className="row wrap shelfActions">
        <input type="search" placeholder="Find a title or alternate name…" aria-label="Find collection titles"
          value={query} onChange={e=>{search(e.target.value);turn(0);select([]);}} />
        <select aria-label="Show titles" value={members?"members":"all"}
          onChange={e=>{showMembers(e.target.value==="members");turn(0);select([]);}}>
          <option value="all">All library titles</option><option value="members">In this collection</option>
        </select>
      </div>
      <div className="row wrap">
        <Button disabled={busy || !ids.length} onClick={()=>write("add")}>Add selected ({ids.length})</Button>
        <Button variant="outline" disabled={busy || !ids.length} onClick={()=>write("remove")}>Remove selected</Button>
      </div>
      <div className="shelfPicker">
        {titles.data?.rows.map(e=>{
          const inSet = e.shelves?.split(",").some(x=>x.trim().toLowerCase()===name.toLowerCase());
          return <label key={e.id}>
            <input type="checkbox" checked={ids.includes(e.id)} disabled={busy}
              onChange={ev=>select(ev.target.checked?[...ids,e.id]:ids.filter(x=>x!==e.id))} />
            <span>{e.title}</span>{inSet && <small>Added</small>}
          </label>;
        })}
      </div>
      {titles.isError ? <p>Unable to load titles.</p> : !titles.data?.rows.length && <p>{titles.isLoading?"Loading…":"No titles here. Try All library titles or change the search."}</p>}
      <div className="row wrap between">
        <button disabled={!page} onClick={()=>{turn(page-1);select([]);}}>Previous</button>
        {titles.data&&<Jump page={page+1} pages={Math.max(1,Math.ceil(titles.data.total/size))} go={n=>{turn(n-1);select([])}}/>}
        <button disabled={(page+1)*16 >= (titles.data?.total??0)} onClick={()=>{turn(page+1);select([]);}}>Next</button>
      </div>
      <button disabled={busy} onClick={()=>toggle(false)}>Done</button>
      <button className="dangerZone" disabled={busy} onClick={()=>{
        if(confirm("Delete “"+name+"”? All titles will remain in your library.")) void write("delete");
      }}>Delete collection</button>
    </section>}
  </div>;
}
