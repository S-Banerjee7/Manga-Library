import {Jump,QuickSort} from "./BrowseControls";
import { Comments } from "./comments";
import { Latest } from "./releases";
import { useEffect, useRef, useState } from "react";
import { Link, NavLink, useSearchParams, useNavigate } from "react-router-dom";
import {
  CirclePlay, CircleCheck, CirclePause, CircleX, Clock, Bookmark,
  Ban,
  Check,
  Heart,
  Plus,
  Shuffle,
  Search,
  ExternalLink,
  X,
  BookOpen,
} from "lucide-react";
import { type Comic, type Entry, save, useData, useUI } from "./api";
import { Button } from "./components/ui/button";
import { Card, Cover, Empty } from "./library";
import { publications } from "./releases";

export const formats = ["manga", "manhwa", "manhua", "novel"] as const;
export type CardData = {
  comic: Comic;
  entry?: Entry;
  bookmark: boolean;
  favorite: boolean;
};
type Response = { cards: CardData[]; sources: string[]; more:boolean };
const display = (card: CardData) =>
  card.entry?.canonical || card.entry?.title || card.comic.title;
const split = (text?: string) =>
  (text || "")
    .split(",")
    .map((x) => x.trim())
    .filter(Boolean);
function Mark({
  card,
  kind,
}: {
  card: CardData;
  kind: "bookmark" | "favorite";
}) {
  const Icon = kind === "favorite" ? Heart : Bookmark;
  const active = card[kind];
  const action = active
    ? "Remove " + kind
    : kind === "bookmark"
      ? "Bookmark"
      : "Favorite";
  return (
    <button
      className={"mark " + kind}
      title={action}
      aria-label={action + " · " + display(card)}
      aria-pressed={active}
      onClick={() =>
        save(
          "discover/" + card.comic.id + "/mark",
          { kind, value: !active, revision: card.entry?.revision },
          "PUT",
          active
            ? "Removed from " + kind + "s"
            : kind === "bookmark"
              ? "Bookmarked"
              : "Added to favorites",
        )
      }
    >
      <Icon fill={active ? "currentColor" : "none"} />
    </button>
  );
}
export function TitleBookmark({ entry }: { entry: Entry }) {
  const { data } = useData<CardData[]>(
    "discover/cards?ids=" + entry.manga,
    undefined,
    !!entry.manga,
  );
  return data?.[0] ? <Mark card={data[0]} kind="bookmark" /> : null;
}
function Actions({
  card,
  detail = false,
}: {
  card: CardData;
  detail?: boolean;
}) {
  const nav = useNavigate();
  return (
    <div className="tileActions">
      {card.entry ? (
        <Link className="openEntry" to={"/title/" + card.entry.id}>
          <Check /> {detail ? "Open in library" : "In library"}
        </Link>
      ) : (
        <button
          className="addEntry"
          onClick={async () => {
            const id = await save(
              "discover/" + card.comic.id + "/add",
              {},
              "POST",
              "Added to library",
            );
            if (detail && typeof id === "number") nav("/title/" + id);
          }}
        >
          <Plus />
          {detail ? "Add to library" : "Add"}
        </button>
      )}
      <Mark card={card} kind="bookmark" />
      <Mark card={card} kind="favorite" />
    </div>
  );
}
function Publication({value}:{value?:string}){
  const key=value||"unknown";
  const Icon=key==="completed"?CircleCheck:key==="hiatus"?CirclePause:key==="cancelled"?CircleX:
    ["ongoing","releasing"].includes(key)?CirclePlay:Clock;
  return <span className="discoverStatus" data-state={key}><Icon size={16}/>{publications[key]||key}</span>
}
export function Preview({ card, close }: { card: CardData; close: () => void }) {
  const ref = useRef<HTMLDialogElement>(null);
  const c = card.comic,
    meta = card.entry || c;
  const message = useUI((s) => s.message);
  useEffect(() => {
    ref.current?.showModal();
  }, []);
  return (
    <dialog
      className="discoveryDetail"
      aria-label="Series details"
      ref={ref}
      onCancel={close}
      onClick={(ev) => {
        if (ev.target === ev.currentTarget) close();
      }}
    >
      <section className="stack">
        <div className="row between">
          <small>
            {c.format?.toUpperCase()} ·{" "}
            {c.url?.startsWith("https://kitsu.app/")?"Kitsu":c.id < 0 ? "MangaUpdates" : "MangaBaka"}
          </small>
          <button aria-label="Close preview" onClick={close}>
            <X />
          </button>
        </div>
        <div className="featureTitle">
          <Cover item={meta} />
          <div className="stack small">
            <h2>{display(card)}</h2>
            {meta.authors && <p>{meta.authors}</p>}
            {!card.entry&&<Publication value={meta.publication}/>}
            <p>
              {[
                card.entry?(publications[meta.publication || ""] || meta.publication):"",
                !card.entry && meta.total
                  ? "Reported total · " + meta.total
                  : "",
                meta.community ? meta.community + "/100" : "",
              ]
                .filter(Boolean)
                .join(" · ")}
            </p>
            {card.entry && (
              <p>
                {card.entry.chapter ? "Last read "+card.entry.chapter : "Unread"} ·{" "}
                <Latest e={card.entry} />
              </p>
            )}
            {meta.genres && (
              <Link
                className="chip"
                to={"/library?genres=" + encodeURIComponent(meta.genres)}
              >
                {meta.genres}
              </Link>
            )}
            {c.url && (
              <a target="_blank" rel="noreferrer" href={c.url}>
                Source <ExternalLink />
              </a>
            )}
          </div>
        </div>
        <Actions card={card} detail />
        {message && <small>{message}</small>}
        <h3>Synopsis</h3>
        <p className="fullPlot">
          {meta.summary || "No synopsis from this source yet."}
        </p>
        <h3>Tags</h3>
        <div className="chips">
          {split(meta.tags).map((t) => (
            <Link
              className="chip"
              to={"/library?tags=" + encodeURIComponent(t)}
              key={t}
            >
              {t}
            </Link>
          ))}
          {!meta.tags && <p>No tags listed.</p>}
        </div>
        <Comments series={c.id} />
      </section>
    </dialog>
  );
}
export function DiscoveryTile({
  card,
  reason,
  canBan,
}: {
  card: CardData;
  reason?: string;
  canBan?: boolean;
}) {
  const [show, open] = useState(false);
  const c = card.comic,
    e = card.entry,
    meta =
      e && !e.manga
        ? {
            ...c,
            ...e,
            cover: undefined,
            summary: e.summary ?? c.summary,
            genres: e.genre_override ?? c.genres,
            tags: e.tag_override ?? c.tags,
          }
        : e || c,
    name = display(card);
  const body = (
    <>
      <div className="coverFrame">
        <Cover
          item={e && !e.manga && !e.has_art && !e.external_cover ? c : meta}
        />
        {c.format && <span className="savedFormat">{c.format}</span>}
        {e && (
          <span className="readingPill">
            <BookOpen />
            {e.chapter ? "Ch. "+e.chapter : <span className="editionBadge">Unread</span>}
            <Latest e={e} compact />
          </span>
        )}
        <div className="peek" aria-hidden="true">
          <b>{meta.genres || c.format}</b>
          <span>{meta.summary || meta.tags || meta.authors}</span>
          <small>{split(meta.tags).slice(0, 2).join(" · ")}</small>
        </div>
      </div>
      <h3>{name}</h3>
    </>
  );
  return (
    <article className="book discoveryTile">
      {canBan && (
        <button
          className="banTitle"
          title="Ban from Discover"
          aria-label={"Ban from Discover · " + name}
          onClick={() => {
            if (
              confirm(
                "Hide “" +
                  name +
                  "” from Discover for all readers? You can restore it in Admin → Banned titles.",
              )
            )
              void save(
                "admin/bans/" + c.id,
                {},
                "PUT",
                "Hidden from Discover",
              );
          }}
        >
          <Ban size={17} />
        </button>
      )}
      {e ? (
        <Link className="coverLink" to={"/title/" + e.id}>
          {body}
        </Link>
      ) : (
        <button
          className="coverLink"
          aria-label={"Details · " + name}
          onClick={() => open(true)}
        >
          {body}
        </button>
      )}
      {c.community!=null && <span className="scoreTag" title="Community rating">◆ {c.community}/100</span>}
      <small className="tileGenre">
        {meta.genres && (
          <Link to={"/library?genres=" + encodeURIComponent(meta.genres)}>
            {meta.genres}
          </Link>
        )}
        {meta.genres && " · "}
        {publications[meta.publication || ""] || meta.publication || c.format}
      </small>
      <Actions card={card} />
      {reason && <p>{reason}</p>}
      {show && <Preview card={card} close={() => open(false)} />}
    </article>
  );
}
function Cards({ cards, canBan }: { cards: CardData[]; canBan?: boolean }) {
  return (
    <div className="gridbooks feedGrid">
      {cards.map((c) => (
        <DiscoveryTile key={c.comic.id} card={c} canBan={canBan} />
      ))}
    </div>
  );
}
export function Feed({ format }: { format: string }) {
  const admin = useData<{ role: string }>("me").data?.role === "ADMIN";
  const [params, change] = useSearchParams();
  const term = params.get("q") || "";
  const round = Number(params.get("mix")) || 0;
  const maxPage=params.get("sort")==="trending"?10000:2147483647;
  const page = Math.max(1, Math.min(maxPage, Math.floor(Number(params.get("page")) || 1)));
  const hot=params.get("sort")==="trending";
  const mode=params.get("mode")==="local"?"local":"global";
  const cached = params.get("cached")==="true";
  useEffect(()=>{window.scrollTo(0,0);},[page,term,round,cached,hot,mode]);
  function go(next:number) {
    const url = new URLSearchParams(params);
    url.set("page", String(next));
    if (!data?.sources.length && data) url.set("cached","true");
    change(url);
  }
  const [asc,direction]=useState(false);
  const [genre,byGenre]=useState(""),[tag,byTag]=useState(""),[order,sort]=useState("");
  useEffect(()=>{byGenre("");byTag("");sort("")},[term,format,hot,mode]);
  const path =
    "discover/feed?" +
    new URLSearchParams({
      format,
      q: term, page:String(page), cached:String(cached),
      shuffle: String(Math.min(1000000, Math.max(0, Math.floor(round)))),
    });
  const {data:remote,isError,isFetching,refetch}=useData<Response>(
    hot?"discover/trending?format="+format+"&page="+page+"&mode="+mode:path,
    term ? undefined : 30 * 60 * 1000,
  );
  const preview=useData<Response>(path.replace("cached=false","cached=true"),undefined,!remote&&!hot&&!cached&&page===1);
  const data=remote||(!hot&&!cached&&page===1&&preview.data?.cards.length?preview.data:undefined);
  const cards=data?.cards||[];
  const visible=cards.filter(({comic:c})=>(!genre||split(c.genres).includes(genre))&&(!tag||split(c.tags).includes(tag)));
  if(order)visible.sort(({comic:a},{comic:b})=>(asc?1:-1)*(order==="Title"?a.title.localeCompare(b.title):
    order==="Rating"?(a.community??-1)-(b.community??-1):(a.total??-1)-(b.total??-1)));
  return (
    <div className="stack">
      <div className="row wrap between feedHead">
        <form
          key={term}
          className="row feedSearch"
          onSubmit={(ev) => {
            ev.preventDefault();
            const q = String(new FormData(ev.currentTarget).get("q")).trim();
            change(q ? { q } : {});
          }}
        >
          <button aria-label="Search discover">
            <Search />
          </button>
          <input
            type="search"
            name="q"
            maxLength={250}
            defaultValue={term}
            placeholder={"Search " + format + "…"}
            aria-label="Search discover titles"
          />
          {term && (
            <button
              type="button"
              aria-label="Clear search"
              onClick={() => change({})}
            >
              <X />
            </button>
          )}
        </form>
        <Button
          onClick={() =>
            change({ mix: String((round + 1) % 999999), ...(term ? {} : {page:String(page)}) })
          }
          disabled={isFetching}
        >
          <Shuffle />
          Shuffle
        </Button>
      </div>
      <div className="row wrap">
        <button className="trendButton" aria-pressed={hot} onClick={()=>change(hot?{}:{sort:"trending"})}>↗ Trending</button>
        {hot?<div role="group" className="chartMode" aria-label="Trending mode">
          {["global","local"].map(key=><button key={key} aria-pressed={mode===key}
            onClick={()=>change({sort:"trending",mode:key})}>{key==="global"?"Global":"Local"}</button>)}
        </div>:
          !remote&&data&&<small>Showing saved results while we check for updates…</small>}
      </div>
      <nav aria-label="Discover formats" className="formatTabs">
        {formats.map((k) => (
          <NavLink key={k} to={"/discover/" + k+(hot?"?sort=trending&mode="+mode:"")}>
            {k}
          </NavLink>
        ))}
      </nav>
      <div className="row between wrap feedNote">
        <small>
          {term
            ? "Results for “" + term + "”"
            : data?.sources.length
              ? "Browse series"
              : "Discover"}
          {data && " · " + (data.sources.join(" + ") || "Previously loaded titles")}
        </small>
        {!hot && remote && <button className="switchSource" onClick={()=>change({
          ...(term?{q:term}:{}),cached:String(!cached)
        })}>{cached?"Try online catalogue":"Browse previously loaded titles"}</button>}
        <Link to="/bookmarks">
          <Bookmark />
          Bookmarks
        </Link>
      </div>
      {!!cards.length && <details className="feedChoices"><summary>Sort &amp; filter this page · {visible.length} titles</summary>
        <div className="row wrap">
          <QuickSort label="Discover order" options={["","Rating","Title","Chapters"]} order={order} asc={asc} change={(v,a)=>{sort(v);direction(a)}}/>
          {(["genres","tags"] as const).map(k=><select key={k} aria-label={"Discover "+k}
            value={k==="genres"?genre:tag} onChange={e=>(k==="genres"?byGenre:byTag)(e.target.value)}>
            <option value="">All {k}</option>
            {[...new Set(cards.flatMap(c=>split(c.comic[k])))].sort().map(s=><option key={s}>{s}</option>)}
          </select>)}
          <button onClick={()=>{byGenre("");byTag("");sort("")}}>Reset</button>
        </div></details>}
      {isError ? (
        <Empty>
          <p>Unable to load titles.</p>
          <button onClick={() => refetch()}>Retry</button>
        </Empty>
      ) : !data ? (
        <div
          className="gridbooks feedGrid"
          aria-label="Loading titles"
          aria-busy="true"
        >
          {Array.from({ length: 12 }, (_, i) => (
            <div className="skeleton cover" key={i} />
          ))}
        </div>
      ) : data.cards.length ? (
        visible.length?<Cards cards={visible} canBan={admin} />:<p>No matches on this page. Adjust filters.</p>
      ) : (
        <Empty>
          <p>
            {hot&&page===1 ? (mode==="global"?"No global results. Try Local or another format.":"No local results for this format yet.")
             : page>1 ? "End of available results."
             : term
              ? "No matching series. Try another title."
              : "No titles here yet. Try a different format or check again later."}
          </p>
          <button onClick={() => refetch()}>Retry</button>
        </Empty>
      )}
      {page > 1 && data?.cards.length === 0 && <button onClick={()=>go(1)}>Back to first page</button>}
      {!!remote && !!visible.length && (page>1 || data?.more) && <nav className="pageBar" aria-label="Discover pages">
        <Button variant="outline" disabled={page===1} onClick={()=>go(page-1)}>Previous</Button>
        <Jump page={page} max={maxPage} go={go}/>
        <Button disabled={!data?.more || page===maxPage} onClick={()=>go(page+1)}>Next</Button>
      </nav>}
    </div>
  );
}
type SavedCard = CardData | { comic: null; entry: Entry };
export function Saved({ favorites = false }: { favorites?: boolean }) {
  const [order,sort]=useState("Newest"),[asc,direction]=useState(false),[page,go]=useState(1);
  const [term, search] = useState("");
  const [format, choose] = useState("");
  const { data, isError } = useData<SavedCard[]>(
    "discover/saved?kind=" + (favorites ? "favorite&includeLibrary=true" : "bookmark"),
  );
  if (isError) return <p>Could not load saved titles.</p>;
  if (!data) return <div className="skeleton" />;
  if (!data.length) return (
    <Empty>
      <p>{favorites ? "Tap a heart in your library or Discover to save a favorite."
        : "Bookmark titles in Discover to come back to them."}</p>
      <Link to="/discover/manga">Discover manga →</Link>
    </Empty>
  );
  const visible = data.filter(({comic, entry}) =>
    (!format || (comic?.format || entry?.format) === format) &&
    [comic?.title, entry?.title, entry?.canonical, comic?.aliases, entry?.aliases]
      .some(name => name?.toLowerCase().includes(term.trim().toLowerCase())));
  const value=(card:SavedCard)=>order==="Title"?card.entry?.title||card.comic?.title||"":
    order==="Rating"?Number(card.entry?.rating??-1):order==="Community"?Number(card.comic?.community??-1):
    order==="Chapters"?Number(card.comic?.total??-1):card.comic?.marked_on||card.entry?.added||"";
  visible.sort((a,b)=>{
    const left=value(a),right=value(b);
    const delta=typeof left==="number"&&typeof right==="number"?left-right:
      String(left).localeCompare(String(right),undefined,{numeric:true,sensitivity:"base"});
    return delta*(asc?1:-1);
  });
  const pages=Math.ceil(visible.length/24),current=Math.max(1,Math.min(page,pages));
  return (
    <section className="stack savedTitles">
      <div className="row between wrap">
        <p aria-live="polite">{visible.length === data.length ? data.length : visible.length+" of "+data.length}
          {" saved · "}<Link to="/discover/manga">Browse Discover →</Link></p>
        <div className="row wrap savedFilters">
          <QuickSort label="Saved order" order={order} asc={asc} options={["Newest","Title","Rating","Community","Chapters"]}
            change={(v,a)=>{sort(v);direction(a);go(1)}}/>
          <input type="search" value={term} onChange={ev=>{search(ev.target.value);go(1)}}
            aria-label="Search saved titles" placeholder="Title or alternate name…" />
          <select value={format} aria-label="Saved format" onChange={ev=>{choose(ev.target.value);go(1)}}>
            <option value="">All formats</option>
            {formats.map(f=><option key={f} value={f}>{f[0].toUpperCase()+f.slice(1)}</option>)}
          </select>
        </div>
      </div>
      {!visible.length && <button onClick={()=>{search(""); choose("");}}>No matches · Clear filters</button>}
      <div className="gridbooks feedGrid">
        {visible.slice((current-1)*24,current*24).map(card => card.comic
          ? <DiscoveryTile key={"c"+card.comic.id} card={card} />
          : <Card key={"e"+card.entry.id} e={card.entry} />)}
      </div>
      {pages>1&&<nav className="pageBar"><Button disabled={current===1} onClick={()=>go(current-1)}>Previous</Button>
        <Jump page={current} pages={pages} go={go}/><Button disabled={current===pages} onClick={()=>go(current+1)}>Next</Button></nav>}
    </section>
  );
}
