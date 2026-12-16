import { useState } from "react";
import { Link } from "react-router-dom";
import { Folder, Plus } from "lucide-react";
import { Button } from "./components/ui/button";
import { type Page, useData, useUI, save } from "./api";

export function Collections() {
  const {data, isError} = useData<Record<string,number>>("collections");
  const [name, choose] = useState("");
  const [draft, edit] = useState("");
  const [query, search] = useState("");
  const [members, showMembers] = useState(false);
  const [page, turn] = useState(0);
  const [ids, select] = useState<number[]>([]);
  const busy = useUI(s=>s.saving);
  const filters = new URLSearchParams({name:query, shelves:members?name:"", sort:"Title",size:"16",page:String(page)});
  const titles = useData<Page>("library?"+filters,undefined,!!name);
  function reset(val:string) {
    choose(val); edit(""); select([]); search(""); turn(0); showMembers(false);
  }
  async function write(action:string) {
    const next = draft.trim();
    if (await save("collections",{action, name:action==="create"?next:name,next,ids},"POST",
      action==="delete"?"Collection removed. Titles kept.":"Collection saved")) {
      if(action==="create" || action==="rename") reset(next);
      else if(action==="delete") reset("");
      else { select([]); turn(0); }
    }
  }
  if (isError) return <p>Could not load collections. Refresh to retry.</p>;
  if (!data) return <div className="skeleton"/>;
  return <div className="stack">
    <section className="panel stack">
      <h2>{name ? "Manage collection" : "New collection"}</h2>
      <form className="row wrap shelfActions" onSubmit={ev=>{ev.preventDefault();void write(name?"rename":"create");}}>
        <input required maxLength={100} value={draft} onChange={e=>edit(e.target.value)}
          placeholder={name?"New name for "+name:"Weekend reads"} aria-label="Collection name" />
        <Button disabled={!draft.trim() || busy}>{!name && <Plus/>}{name?"Rename":"Create collection"}</Button>
        {name && <button type="button" onClick={()=>reset("")}>New collection</button>}
      </form>
      <div className="row wrap">
        {Object.entries(data).map(([key,n])=>
          <button key={key} className="shelfChip" aria-pressed={name===key} onClick={()=>reset(key)}>
            <Folder size={16}/>{key} · {n}
          </button>)}
      </div>
      {!name && <p>Create a collection or select one above to manage its titles. Each title can belong to several collections.</p>}
    </section>
    {name && <section className="panel stack shelfManage">
      <div className="row wrap between">
        <h2>{name} · {data[name]??0}</h2>
        <Link to={"/library?shelves="+encodeURIComponent(name)}>Open in library →</Link>
      </div>
      <div className="row wrap shelfActions">
        <input type="search" placeholder="Find titles or aliases…" aria-label="Find collection titles"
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
        <small>Page {page+1} · {titles.data?.total??0} titles</small>
        <button disabled={(page+1)*16 >= (titles.data?.total??0)} onClick={()=>{turn(page+1);select([]);}}>Next</button>
      </div>
      <button className="dangerZone" disabled={busy} onClick={()=>{
        if(confirm("Delete “"+name+"”? All titles will remain in your library.")) void write("delete");
      }}>Delete collection</button>
    </section>}
  </div>;
}
