import {useBackground} from "./Backgrounds";
import {AskButton} from "./Moriarty";
import { ReadingPass } from "./ReadingPass";
import {hourHere,calendarDate,eventTime,readerZone} from "./clock";
import {CalendarBoards} from "./CalendarBoards";
import {Jump,QuickSort} from "./BrowseControls";
import { Published, publishedOrder } from "./Published";
import { ReadingActions, StatusTag, useReading, usePending, confirmDrop } from "./ReadingActions";
import { Releases, status, publications, PublicationBadge } from "./releases";
import { SlidersHorizontal, Table2 } from "lucide-react";
import { LabelEditor, type Index } from "./genres";
import { useState, useEffect, type ReactNode } from "react";
import {
  Link,
  useNavigate,
  useParams,
  useSearchParams,
} from "react-router-dom";
import {
  BookOpen,
  Bookmark,
  CheckCircle2,
  Star,
  Upload,
  ArrowRight,
  Undo2,
  Trash2,
  RefreshCw,
  LayoutGrid,
  List,
} from "lucide-react";

import {
  type Comic,
  type Entry,
  statusBlocked,
  type Page,
  type Stats,
  statuses,
  request,
  save,
  update,
  useData,
  useUI,
  date,
} from "./api";
import { Button } from "./components/ui/button";
import { MatchEditor, UndoMatch, decide } from "./review";
import { Comments } from "./comments";
import { ReleaseInbox } from "./Inbox";
import { Latest } from "./releases";
export function Empty({ children }: { children: ReactNode }) {
  return (
    <div className="empty">
      <BookOpen />
      {children}
    </div>
  );
}
export function Cover({ item }: { item: Comic }) {
  const [failed, set] = useState("");
  const e = item as Entry;
  const catalogueId="manga" in item?e.manga:item.id;
  const src = e.has_art
    ? "/api/library/" + e.id + "/art?v=" + e.revision
    : e.external_cover
      ? "/api/library/" + e.id + "/source-cover?v=" + e.revision
      : catalogueId!=null&&(item.cover||catalogueId<0)
        ? "/api/covers/" + catalogueId
        : "";
  return src && failed !== src ? (
    <img
      className="cover"
      referrerPolicy="no-referrer"
      loading="lazy"
      src={src}
      alt={item.title}
      onError={() => set(src)}
    />
  ) : (
    <div className="cover placeholder">
      <BookOpen />
      <b>{item.title}</b>
    </div>
  );
}
export function Stars({
  value,
  rate,
}: {
  value: number | null;
  rate: (n: number | null) => void;
}) {
  const [hover, set] = useState<number | null>(null);
  return (
    <div className="stars" onMouseLeave={() => set(null)}>
      {[1, 2, 3, 4, 5].map((i) => (
        <div key={i}>
          <Star />
          <span
            style={{
              width:
                Math.min(
                  100,
                  Math.max(0, ((hover ?? value ?? 0) - i + 1) * 100),
                ) + "%",
            }}
          >
            <Star fill="currentColor" />
          </span>
          {(i === 1 ? [1] : [i - 0.5, i]).map((n) => (
            <button
              type="button"
              key={n}
              title={n + " stars"}
              aria-label={"Rate " + n}
              onMouseEnter={() => set(n)}
              onClick={() => rate(n)}
            />
          ))}
        </div>
      ))}
      <button
        type="button"
        className="clear"
        title="Clear rating"
        aria-label="Clear rating"
        onClick={() => rate(null)}
      >
        {value ?? "—"}
      </button>
    </div>
  );
}
export function Card({ e, track=false }: { e: Entry; track?:boolean }) {
  const reading=useReading(e), pending=usePending(e);
  return (
    <article className="book">
      <Link className="coverLink" to={"/title/" + e.id}>
        <div className="coverFrame">
          <Cover item={e} />
          <div className="peek" aria-hidden="true">
            <b>{e.genres || e.format || e.status}</b>
            <span>
              {e.summary || e.notes || e.tags || "Open for chapter history"}
            </span>
            <small>{e.authors || "Series · " + status(e)}</small>
          </div>
        </div>
        <h3>{e.canonical || e.title}</h3>
      </Link>
      <div className="row between">
        <p className="chapterMini">
          {e.chapter ? "Ch. "+e.chapter : <span className="editionBadge">Unread</span>} <Latest e={e} compact />
        </p>
        <StatusTag e={e}/>
      </div>
      <ReadingActions entry={e}/>
      <small className="pub">
        {e.format && <span className="editionBadge">{e.format}</span>}
        Series · {status(e)}{" "}
        {e.genres && (
          <>
            {" "}
            ·{" "}
            <Link to={"/library?genres=" + encodeURIComponent(e.genres)}>
              {e.genres}
            </Link>
          </>
        )}
      </small>
      {track ? <div className="row between shelfStep">
        <small>{reading.status==="Dropped"?"Progress locked":"Progress"}</small>
        <button disabled={pending||reading.status==="Dropped"} aria-label={"Read one more chapter of "+e.title}
          onClick={()=>save("progress",[step(e,"add",1)],"POST","Progress updated")}>+1</button>
      </div> : <Stars value={e.rating} rate={(rating) => update(e, { rating })} />}
    </article>
  );
}
export function Totals({ s }: { s: Stats }) {
  return (
    <div className="totals">
      {(
        [
          ["Total titles", s.total, BookOpen, "var(--tint,#c682ff)"],
          ["Reading", s.reading, Bookmark, "#6bbcfa"],
          ["Completed", s.completed, CheckCircle2, "#58dda6"],
          ["Avg. rating", s.average ?? "—", Star, "#ffc452"],
        ] as const
      ).map(([name, value, Icon, color]) => {
        const body=<>
          <Icon color={color} />
          <div>
            <small>{name}</small>
            <strong>{value}</strong>
          </div>
        </>;
        return name==="Avg. rating"?<div key={name}>{body}</div>:
          <Link key={name} aria-label={name+" · "+value} to={name==="Total titles"?"/library":"/library?status="+name}>{body}</Link>
      })}
    </div>
  );
}
export function Dashboard() {
  const background=useBackground("dashboard");
  const {data:me}=useData<{username:string;display_name?:string}>("me");
  const [hour,setHour]=useState(()=>hourHere());
  useEffect(()=>{
    const update=()=>setHour(hourHere());
    const id=setInterval(update,60000);
    window.addEventListener("focus",update);
    return ()=>{clearInterval(id);window.removeEventListener("focus",update)};
  },[]);
  const greeting=hour<5?"Good evening":hour<12?"Good morning":hour<17?"Good afternoon":"Good evening";
  const name=me?.display_name?.trim() || (me?.username==="admin"?"Admin":me?.username) || "Reader";
  const { data: s } = useData<Stats>("analytics", 8000),
    { data } = useData<Page>("library?size=6", 8000);
  const { data: recent } = useData<Page>(
    "library?size=6&sort=Last+read&recent=true&manageable=true",
    15000,
  );
  return (
    <div className="stack dashboard">
      <ReleaseInbox />
      <section className="hero" style={background}>
        <h2 style={{overflowWrap:"anywhere"}}>{greeting}, {name}</h2>
        <p>
          {s?.total
            ? "Update your chapters or bring more titles into your collection."
            : "Bring your reading list and chapter progress into one place."}
        </p>
        <div className="row">
          <Button asChild>
            <Link to="/imports">
              <Upload /> Import list
            </Link>
          </Button>
          {!!s?.total && <Link to="/chapters">Chapter Manager →</Link>}
        </div>
      </section>
      {s && <Totals s={s} />}
      {!!recent?.total && (
        <>
          <div className="row between">
            <h2>Continue reading</h2>
            <Link to="/chapters">
              Manage <ArrowRight />
            </Link>
          </div>
          <div className="gridbooks recent">
            {recent.rows.map((e) => (
              <Card key={e.id} e={e} />
            ))}
          </div>
        </>
      )}
      <div className="row between">
        <h2>Recently added</h2>
        <Link to="/library">
          View library <ArrowRight />
        </Link>
      </div>
      {!data ? (
        <div className="skeleton" />
      ) : !data.total ? (
        <Empty>Your shelf is empty.</Empty>
      ) : (
        <div className="gridbooks recent">
          {data.rows.map((e) => (
            <Card key={e.id} e={e} />
          ))}
        </div>
      )}
      {!!s?.review && (
        <Link to="/review">
          {s.review} {s.review === 1 ? "match to review" : "matches to review"} →
        </Link>
      )}
    </div>
  );
}
const step = (e: Entry, action: string, amount?: number, label?: string) => ({
  id: e.id,
  revision: e.revision,
  action,
  amount,
  label,
});
function Progress({ e }: { e: Entry }) {
  const pending=usePending(e);
  const busy=useUI(s=>s.saving)||pending||e.status==="Dropped";
  const [label, set] = useState(e.chapter);
  useEffect(() => set(e.chapter), [e.chapter]);
  const move = (action: string, amount?: number) =>
    save(
      "progress",
      [step(e, action, amount, label)],
      "POST",
      "Progress updated",
    );
  return (
    <fieldset className="progressTools stack small" disabled={e.status==="Dropped"||pending}>
      {e.status==="Dropped"&&<small className="freezeNote">Progress and alerts are paused. Change Dropped to Reading to continue.</small>}
      <div className="row wrap controls">
        <button disabled={busy || !e.chapter} onClick={() => move("add", -1)}>−1</button>
        <input
          disabled={busy} placeholder="Unread" aria-label={"Current chapter for " + e.title}
          maxLength={100}
          value={label}
          onChange={(ev) => set(ev.target.value)}
          onKeyDown={(ev) => {
            if (ev.key === "Enter") move("set");
          }}
        />
        {[1, 5, 10].map((n) => (
          <button disabled={busy} key={n} onClick={() => move("add", n)}>
            +{n}
          </button>
        ))}
        <button disabled={busy} onClick={() => move("set")}>Set chapter</button>
        <button disabled={busy} onClick={() => move("undo")}>
          <Undo2 /> Undo
        </button>
      </div>
      <div className="row wrap">
        <button
          onClick={() => {
            const n = prompt("How many chapters do you want to add? Enter a whole number.");
            if (n && Number.isSafeInteger(Number(n))) move("add", Number(n));
          }}
        >
          Add chapters
        </button>
        <button
          onClick={() => {
            if (confirm("Clear the current position?")) move("reset");
          }}
        >
          Reset
        </button>
        {!!e.total && e.publication === "completed" && (
          <button
            onClick={() =>
              save("progress", [step(e, "set", 0, String(e.total))])
            }
          >
            Set to total ({e.total})
          </button>
        )}
      </div>
    </fieldset>
  );
}
type Chapter = { id: number; label: string; is_read: boolean; sort_no: number };
function Records({ e }: { e: Entry }) {
  const pending=usePending(e);
  const busy=useUI(s=>s.saving)||pending||e.status==="Dropped";
  const path = "library/" + e.id + "/chapters";
  const { data = [] } = useData<Chapter[]>(path);
  const [edit, set] = useState<Chapter | null>(null);
  return (
    <details className="records">
      <summary>Chapter records ({data.length})</summary>
      <div className="stack small">
        {data.map((c) => (
          <div className="row wrap" key={c.id}>
            <input
              type="checkbox"
              disabled={busy} aria-label={"Read " + c.label}
              checked={!!c.is_read}
              onChange={() =>
                save(
                  path + "?key=" + c.id,
                  { label: c.label, order: c.sort_no, read: !c.is_read },
                  "PUT",
                )
              }
            />
            <span>{c.label}</span>
            <button disabled={busy} onClick={() => set(c)}>Edit</button>
            <button
              disabled={busy} title="Remove chapter"
              onClick={() => {
                if (confirm("Remove this chapter record?"))
                  save(path + "?key=" + c.id, undefined, "DELETE");
              }}
            >
              <Trash2 />
            </button>
          </div>
        ))}
        <small>The chapter label is the exact name or number shown by the source. Set its position separately to control the order here. History tracks your progress changes.</small>
        <form
          key={edit?.id ?? 0}
          className="row wrap controls"
          onSubmit={async (ev) => {
            ev.preventDefault();
            const f = ev.currentTarget,
              d = new FormData(f);
            if (
              await save(
                path + (edit ? "?key=" + edit.id : ""),
                {
                  label: d.get("label"),
                  order: Number(d.get("order")),
                  read: d.has("read"),
                },
                "PUT",
              )
            ) {
              f.reset();
              set(null);
            }
          }}
        >
          <label>Chapter label<input
            required
            name="label"
            aria-label="Chapter label"
            placeholder="e.g. 12.5 or Extra A"
            defaultValue={edit?.label}
          /></label>
          <label>Position<input
            name="order"
            aria-label="Sort order"
            type="number"
            defaultValue={edit?.sort_no ?? data.length + 1}
          /></label>
          <label>
            <input
              name="read"
              type="checkbox"
              defaultChecked={!!edit?.is_read}
            />{" "}
            Read
          </label>
          <button disabled={busy}>{edit ? "Update record" : "Add record"}</button>
        </form>
      </div>
    </details>
  );
}
const libraryKeys = [
  "coverage", "started", "unread", "favorite",
  "minPublished", "maxPublished", "sort", "dir",
  "genres",
  "tags",
  "shelves",
  "format",
  "status",
  "publication",
  "rating",
];
function libraryFilters(params: URLSearchParams): Record<string, string> {
  const filters = Object.fromEntries(
    libraryKeys.map((key) => [key, params.get(key) ?? ""]),
  );
  if (!filters.sort && localStorage.vaultSort !== "Newest") filters.sort = localStorage.vaultSort || "";
  filters.rating = filters.rating.replace(/\.0$/, "");
  return filters;
}

export function Library({ mode }: { mode: string }) {
  const [table, showTable] = useState(localStorage.vaultView === "table"),
    [expanded, toggle] = useState(false);
  const [params] = useSearchParams(),
    [q, setQ] = useState(params.get("name") || params.get("q") || ""),
    [filters, set] = useState<Record<string, string>>(libraryFilters(params)),
    [page, num] = useState(0),
    [list, view] = useState(localStorage.vaultView === "list"),
    [selected, select] = useState<number[]>([]);
  useEffect(() => {
    setQ(params.get("name") || params.get("q") || "");
    toggle(libraryKeys.some((key) => !["coverage","started","unread","favorite","minPublished","maxPublished","sort"].includes(key) && params.has(key)));
    set(libraryFilters(params));
    num(0);
  }, [params]);
  useEffect(() => {
    const t = setTimeout(() => {
      set((f) => ({ ...f, [params.has("name") ? "name" : "q"]: q }));
      num(0);
    }, 300);
    return () => clearTimeout(t);
  }, [q, params]);
  const [bulkRating, chooseRating] = useState("4.5");
  const chapters = mode === "chapters",
    size = chapters ? 12 : (Number(localStorage.vaultSize) || 24);
  const url =
    "library?" +
    new URLSearchParams({
      ...filters,
      manageable: String(chapters),
      page: String(page),
      size: String(size),
      favorite: mode === "favorites" ? "true" : filters.favorite || "",
      sync_state: mode === "review" ? "review" : "",
    });
  const { data, isError, error } = useData<Page>(url, 12000);
  useEffect(() => select([]), [url]);
  useEffect(()=>{
    if(data && page>0 && page*size>=data.total) num(Math.max(0,Math.ceil(data.total/size)-1));
  },[page,data,size]);
  const filter = (key: string, label: string, values: string[]) => (
    <select
      aria-label={label}
      value={filters[key] || ""}
      onChange={(e) => {
        set({ ...filters, [key]: e.target.value });
        num(0);
      }}
    >
      <option value="">{label}</option>
      {values.map((v) => (
        <option key={v}>{v}</option>
      ))}
    </select>
  );
  const labels = useData<Index>("labels").data;
  const chosen = data?.rows.filter((e) => selected.includes(e.id)) ?? [];
  return (
    <div className="stack">
      <div className="row wrap filters">
        <input
          placeholder="Filter titles…"
          aria-label="Filter titles"
          value={q}
          onChange={(e) => setQ(e.target.value)}
        />
        {chapters?<AskButton personal label="Find unread chapters" initial="Unread chapters"/>:q.trim()&&<AskButton personal label="Search my shelf" initial={("My library "+q).slice(0,240)}/>}
        <QuickSort label="Library order" order={filters.sort==="Oldest"?"Newest":filters.sort||"Newest"}
          asc={filters.dir?filters.dir==="asc":["Title","Oldest"].includes(filters.sort)}
          change={(sort,asc)=>{set({...filters,sort,dir:asc?"asc":"desc"});num(0)}}/>
        <div className="row viewbar">
          {!chapters && mode!=="review" && <button title="Unread titles" aria-label="Unread titles"
            aria-pressed={filters.unread==="true"} onClick={()=>{set({...filters,unread:filters.unread?"":"true",started:""});num(0);}}>
            <BookOpen />
          </button>}
          <button
            title="Filters"
            aria-label="Filters"
            aria-expanded={expanded}
            onClick={() => toggle(!expanded)}
          >
            <SlidersHorizontal />
            {[
              "minPublished", "maxPublished",
              "genres",
              "tags",
              "format",
              "publication",
              "rating",
              "status",
            ].filter((k) => filters[k]).length || ""}
          </button>
          {!chapters && mode !== "review" && (
            <>
              <button
                title="Grid"
                aria-pressed={!list && !table}
                onClick={() => {
                  view(false);
                  showTable(false);
                }}
              >
                <LayoutGrid />
              </button>
              <button
                title="List"
                aria-pressed={list && !table}
                onClick={() => {
                  view(true);
                  showTable(false);
                }}
              >
                <List />
              </button>
              <button
                title="Table"
                aria-pressed={table}
                onClick={() => showTable(true)}
              >
                <Table2 />
              </button>
            </>
          )}
        </div>
      </div>
      {(expanded || filters.sort === publishedOrder || filters.minPublished || filters.maxPublished) && (
        <div className="row wrap filters extra">
          <Published values={filters} change={(key, value) => {
            set({ ...filters, [key]: value, sort: filters.sort || publishedOrder });
            num(0);
          }} />
          {!expanded && (filters.minPublished || filters.maxPublished) &&
            <button onClick={() => {set({...filters, minPublished:"", maxPublished:""}); num(0);}}>
              Clear range
            </button>}
          {expanded && <>
          {filter(
            "genres",
            "All genres",
            (labels?.genres || []).map((t) => t.name).sort(),
          )}
          {filter(
            "tags",
            "All tags",
            (labels?.tags || []).map((t) => t.name).sort(),
          )}
          {filter("status", "All statuses", chapters?statuses.filter(s=>s!=="Completed"&&s!=="Dropped"):statuses)}
          {filter("format", "All formats", [
            "manga",
            "manhwa",
            "manhua",
            "oel",
            "novel",
            "other",
          ])}
          {filter("rating", "Any rating", [
            "none",
            "1",
            "1.5",
            "2",
            "2.5",
            "3",
            "3.5",
            "4",
            "4.5",
            "5",
          ])}
          <select
            aria-label="Publication"
            value={filters.publication || ""}
            onChange={(ev) => {
              set({ ...filters, publication: ev.target.value });
              num(0);
            }}
          >
            <option value="">Publication</option>
            {Object.entries(publications).map(([k, v]) => (
              <option key={k} value={k}>
                {v}
              </option>
            ))}
          </select>
          <button
            onClick={() => {
              set({});
              setQ("");
              num(0);
            }}
          >
            Clear filters
          </button>
          </>}
        </div>
      )}
      <div className="row between wrap">
        <p>
          {data?.total ?? "…"} titles{" "}
          {filters.shelves && " · " + filters.shelves}
          {["coverage","unread","started","favorite"].map(k=>filters[k] &&
            <button key={k} className="editionBadge" onClick={()=>{set({...filters,[k]:""});num(0);}}>
              {k==="coverage"?filters[k]:k==="favorite"?"Favorites":k==="started"?"With progress":"Unread"} ×
            </button>)}
        </p>
        {chapters && (
          <>
            <button aria-pressed={filters.unread==="true"} onClick={()=>{set({...filters,unread:filters.unread?"":"true",started:""});num(0);}}>Unread only</button>
            <Link to="/imports">Import updates →</Link>
            {!!chosen.length && (
              <>
                <select
                  aria-label="Bulk rating"
                  value={bulkRating}
                  onChange={(ev) => chooseRating(ev.target.value)}
                >
                  {[
                    "1",
                    "1.5",
                    "2",
                    "2.5",
                    "3",
                    "3.5",
                    "4",
                    "4.5",
                    "5",
                    "Unrated",
                  ].map((x) => (
                    <option key={x}>{x}</option>
                  ))}
                </select>
                <Button
                  variant="outline"
                  onClick={async () => {
                    if (
                      confirm("Rate " + chosen.length + " selected titles?") &&
                      (await save(
                        "ratings",
                        {
                          titles: chosen.map(({ id, revision }) => ({
                            id,
                            revision,
                          })),
                          rating:
                            bulkRating === "Unrated"
                              ? null
                              : Number(bulkRating),
                        },
                        "PUT",
                      ))
                    )
                      select([]);
                  }}
                >
                  Apply rating
                </Button>
              </>
            )}
            {!!chosen.length && (
              <Button
                onClick={async () => {
                  if (
                    await save(
                      "progress",
                      chosen.map((e) => step(e, "add", 1)),
                    )
                  )
                    select([]);
                }}
              >
                +1 to selected ({chosen.length})
              </Button>
            )}
          </>
        )}
      </div>
      {isError ? (
        <p role="alert">{error?.message || "Could not load your library."}</p>
      ) : !data ? (
        <div className="skeleton" />
      ) : !data.total ? (
        <Empty>
          {mode === "review"
            ? "No matches awaiting review."
            : mode === "favorites"
              ? "No library favorites yet."
              : "No titles found."}
        </Empty>
      ) : table && !chapters ? (
        <div className="overflow-x-auto">
          <table>
            <thead>
              <tr>
                {[
                  "Title",
                  "Chapter",
                  "Published",
                  "Publication",
                  "Reported total",
                  "Your status",
                  "Rating",
                  "Last read",
                ].map((s) => (
                  <th key={s}>{s}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {data.rows.map((e) => (
                <tr key={e.id}>
                  <td>
                    <Link to={"/title/" + e.id}>{e.title}</Link>
                  </td>
                  <td>{e.chapter || "Unread"}</td>
                  <td>
                    <Latest e={e} />
                  </td>
                  <td>{status(e)}</td>
                  <td>{e.total ?? "—"}</td>
                  <td><StatusTag e={e}/>{e.status==="Unclassified"&&e.status}<ReadingActions entry={e}/></td>
                  <td>{e.rating ?? "—"}</td>
                  <td>{date(e.last_read)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : chapters || list || mode === "review" ? (
        data.rows.map((e) => (
          <article key={e.id} className="panel linebook">
            {chapters && (
              <input
                type="checkbox"
                checked={selected.includes(e.id)}
                aria-label={"Select " + e.title}
                onChange={() =>
                  select(
                    selected.includes(e.id)
                      ? selected.filter((x) => x !== e.id)
                      : [...selected, e.id],
                  )
                }
              />
            )}
            <Link to={"/title/" + e.id}>
              <Cover item={e} />
            </Link>
            <div className="stack small grow">
              <Link to={"/title/" + e.id}>
                <h3>{e.canonical || e.title}</h3>
              </Link>
              <p>
                {e.format && e.format + " · "}
                <StatusTag e={e}/> {e.chapter ? "Ch. "+e.chapter : <span className="editionBadge">Unread</span>} <Latest e={e} compact /> ·{" "}
                Series · {status(e)} · Last read {date(e.last_read)}
              </p>
              <Stars
                value={e.rating}
                rate={(rating) => update(e, { rating })}
              />
              {chapters && (
                <>
                  <Progress e={e} />
                  <Records e={e} />
                  <details>
                    <summary>History</summary>
                    <HistoryPage id={e.id} />
                  </details>
                </>
              )}
              {mode === "review" && (
                <Link to={"/title/" + e.id + "?match=1"}>Review match →</Link>
              )}
            </div>
            <ReadingActions entry={e}/>
          </article>
        ))
      ) : (
        <div className="gridbooks">
          {data.rows.map((e) => (
            <Card key={e.id} e={e} />
          ))}
        </div>
      )}
      {data && data.total > size && (
        <div className="row">
          <Button disabled={!page} onClick={() => num(page - 1)}>
            Previous
          </Button>
          <Jump page={page+1} pages={Math.ceil(data.total/size)} go={n=>num(n-1)}/>
          <Button
            disabled={(page + 1) * size >= data.total}
            onClick={() => num(page + 1)}
          >
            Next
          </Button>
        </div>
      )}
    </div>
  );
}
export function Details() {
  const { id } = useParams(),
    [params] = useSearchParams(),
    [match, set] = useState(params.has("match"));
  const { data: e, isError } = useData<Entry>("library/" + id, 9000);
  useEffect(() => {
    if (e && params.has("labels"))
      document.getElementById("labels")?.scrollIntoView({ block: "start" });
  }, [!!e, params]);
  if (!e)
    return isError ? (
      <Link to="/library">Return to library</Link>
    ) : (
      <div className="skeleton" />
    );
  return <TitleDetails key={e.id} entry={e} match={match} set={set}/>;
}
function TitleDetails({entry,match,set}:{entry:Entry;match:boolean;set:(value:boolean)=>void}){
  const savingDetails=useUI(s=>s.saving);
  const admin=useData<{role:string}>("me").data?.role==="ADMIN";
  const e=useReading(entry),pending=usePending(entry),id=e.id,nav=useNavigate();
  return (
    <div className="stack">
      <div className="row wrap between detailBar">
        <Link to="/library">← My Library</Link>
        <div className="row wrap">
          <button
            onClick={() =>
              document
                .getElementById("personal")
                ?.scrollIntoView({ behavior: "smooth" })
            }
          >
            Edit title
          </button>
          <Button variant="outline" onClick={() => set(!match)}>
            {match ? "Close matches" : "Review match"}
          </Button>
        </div>
      </div>
      <UndoMatch e={e} done={() => set(false)} />
      {match && (
        <MatchEditor
          key={"match:" + e.id + ":" + e.revision}
          e={e}
          done={() => set(false)}
        />
      )}
      <div className="detail">
        <div>
          <Cover item={e} />
        </div>
        <div className="stack">
          <div className="row between detailName">
            <h1>{e.canonical || e.title}</h1>
            <ReadingActions entry={e}/>
            {e.manga!=null&&<AskButton subject={e.manga} title={e.canonical||e.title} label="Ask about this title"/>}
          </div>
          <div className="row wrap">
            {e.status !== "Unclassified" && (
              <span className="personalState">Your status <StatusTag e={e}/></span>
            )}
            <PublicationBadge entry={e} />
          </div>
          <div>
            <p>{[
              e.format,
              e.authors,
              e.community ? "Community " + e.community + "/100" : "",
            ]
              .filter(Boolean)
              .join(" · ") || "No book details yet"}</p>
          </div>
          {e.canonical && e.title !== e.canonical && (
            <small>Saved as {e.title}</small>
          )}
          {e.manga && e.sync_state === "review" && (
            <div className="row wrap sourceBox">
              <p>Check this suggested match</p>
              <button onClick={() => decide(e, "confirm")}>
                Confirm match
              </button>
              <button
                onClick={() => {
                  set(true);
                  window.scrollTo(0, 0);
                }}
              >
                Find another
              </button>
            </div>
          )}
          <Stars value={e.rating} rate={(rating) => update(e, { rating })} />
          <div className="row wrap">
            <strong>Current chapter · {e.chapter || "Unread"}</strong>
            <Latest e={e} />
          </div>
          {e.summary && (
            <details className="plot">
              <summary>
                <h2>Synopsis</h2>
                <p className="summaryLead">{e.summary}</p>
              </summary>
            </details>
          )}
          <Progress e={e} />
          <fieldset className="progressTools" disabled={pending||e.status==="Dropped"}><Records e={e}/></fieldset>
          <div className="row wrap">
            <button
              onClick={() =>
                document.getElementById("discussion")?.scrollIntoView()
              }
            >
              Comments ↓
            </button>
            <button
              onClick={() =>
                save("library/" + id + "/sync", {}, "POST", "We’ll check for updated details shortly.")
              }
            >
              <RefreshCw /> Refresh
            </button>
            {admin && e.edition_uid && <details><summary>Edition UUID</summary><code style={{overflowWrap:"anywhere"}}>{e.edition_uid}</code></details>}
            {e.managed_link && <a href={e.managed_link} target="_blank" rel="noreferrer">Edition source ↗</a>}
            {e.url && (
              <a href={e.url} target="_blank" rel="noreferrer">
                {e.url?.startsWith("https://kitsu.app/")?"Kitsu":e.manga && e.manga < 0 ? "MangaUpdates" : "MangaBaka"} ↗
              </a>
            )}
          </div>
        </div>
      </div>

      <Releases key={"feed:" + e.id} e={e} />
      <Comments
        key={
          "comments:" + e.id + ":" + e.manga + ":" + e.edition + ":" + e.title
        }
        series={e.manga ?? 0}
        entry={e}
      />
      <div id="labels">
        <LabelEditor e={e} key={e.id} />
      </div>
      {e.aliases && (
        <section className="panel stack">
          <details>
            <summary>Other names</summary>
            {e.aliases}
          </details>
        </section>
      )}
      <form
        id="personal"
        key={e.id}
        className="panel stack"
        onSubmit={(ev) => {
          ev.preventDefault();
          const patch=Object.fromEntries(new FormData(ev.currentTarget));
          if(patch.status==="Dropped"&&e.status!=="Dropped"&&!confirmDrop(e)){
            (ev.currentTarget.elements.namedItem("status") as HTMLSelectElement).value=e.status;
            return;
          }
          if(!pending)update(e,patch);
        }}
      >
        <h2>Personal details</h2>
        <div className="row wrap">
          <label>
            Personal title
            <input name="title" required defaultValue={e.title} />
          </label>
          <label>
            Reading status
            <select key={e.status} name="status" defaultValue={e.status}>
              {statuses.map((s) => (
                <option key={s} disabled={statusBlocked(e, s)}>{s}</option>
              ))}
            </select>
          </label>
        </div>
        <CollectionPicker entry={e} pending={pending}/>
        <label>
          Notes
          <textarea name="notes" defaultValue={e.notes || ""} />
        </label>
        <p>
          Added {date(e.added)} · Modified {date(e.modified)}
        </p>
        <div className="row between">
          <Button disabled={pending||savingDetails}>Save details</Button>
          <button
            type="button"
            className="danger"
            onClick={async () => {
              if (
                confirm("Remove this title, chapter records and history?") &&
                (await save(
                  "library/" + id + "?revision=" + e.revision,
                  undefined,
                  "DELETE",
                  "Removed",
                ))
              )
                nav("/library");
            }}
          >
            <Trash2 /> Remove
          </button>
        </div>
      </form>
      <ReadingPass entry={e} pending={!!pending}/>
      <h2>Reading history</h2>
      <HistoryPage id={e.id} />
    </div>
  );
}
type EvidenceCheck={
  state:string;recorded:number;missing:number;renamed:number;reordered:boolean;
  spacingChanged:boolean;sourcesChanged:boolean;example:string;
};

function RecheckEvidence({event,entry}:{event:number;entry:number}){
  const [result,setResult]=useState<EvidenceCheck>();
  const [busy,setBusy]=useState(false);
  async function check(){
    setBusy(true);
    try{setResult(await request<EvidenceCheck>("history/"+event+"/evidence"))}
    catch{setResult(undefined);setFailed(true)}
    finally{setBusy(false)}
  }
  const [failed,setFailed]=useState(false);
  const message=result?.state==="match"?`Available list matches all ${result.recorded} recorded chapters.`:
    result?.state==="changed"?[
      result.missing&&result.missing+" missing",result.renamed&&result.renamed+" renamed",
      result.reordered&&"Order changed",result.spacingChanged&&"Chapter gaps changed",
      result.sourcesChanged&&"Source changed",result.example
    ].filter(Boolean).join(" · "):
    result?.state==="edition"?"Edition changed. Check the linked edition.":
    result?.state==="loading"?"Still checking chapter lists. Try again shortly.":
    "The available list can’t confirm this report.";
  return <div style={{minWidth:0,overflowWrap:"anywhere"}}>
    <button type="button" disabled={busy} onClick={check}>{busy?"Checking…":"Recheck evidence"}</button>
    {!busy&&(result||failed)&&<small role="status" style={{display:"block"}}>{message} History unchanged.{" "}
      <Link to={"/title/"+entry+"#chapters"} onClick={()=>document.getElementById("chapters")?.scrollIntoView({block:"start"})}>Review sources</Link>
    </small>}
  </div>;
}

export function HistoryPage({ id }: { id?: number }) {
  const { data } = useData<
    {
      id: number;
      entry_id: number;
      title: string;
      previous: string;
      current_label: string;
      origin?: string;
      source: string;
      happened: string;
      original_gain?:number; count_before?:number; count_after?:number;
      report_day?:string; activity_basis?:string; active_gain?:number; report_zone?:string; undone?:boolean; reverses?:string;
    }[]
  >("history" + (id ? "?id=" + id : ""));
  return (
    <div className="activityList">
      {data?.length ? (
        data.map((h) => (
          <div className="activityItem" key={h.id}>
            <Link to={"/title/" + h.entry_id}>{h.title}</Link>
            <span>
              {h.count_before!=null?<>Report credit · {h.count_before} → <b>{h.count_after}</b></>:
                <>{h.previous || "Unread"} → <b>{h.current_label || "Unread"}</b></>}
            </span>
            <small>{h.origin || (h.source === "manual" ? "Source unknown" : h.source)}
              {h.reverses?" · Undo":h.source==="initial"?" · Starting position":h.origin && h.source!=="manual" && h.source!=="first" && " · "+h.source}
              {h.activity_basis==="reported"?" · Reader-reported":h.activity_basis==="verified"?" · Verified chapters":""}
              {h.original_gain!=null&&h.original_gain!==h.active_gain?
                " · "+h.original_gain+" original · "+(h.undone?0:h.active_gain)+" active":
                !!h.active_gain&&!h.undone && " · +"+h.active_gain}</small>
            {h.activity_basis==="verified"&&<RecheckEvidence event={h.id} entry={h.entry_id}/>}
            <time dateTime={h.happened} style={{whiteSpace:"normal",overflowWrap:"anywhere"}}>
              {eventTime(h.happened||h.report_day)}{h.undone ? " · Undone" : ""}
              {h.report_day&&h.happened&&h.report_zone&&h.report_zone!==readerZone&&
                <small> · Recorded for {calendarDate(h.report_day)} ({h.report_zone})</small>}
            </time>
          </div>
        ))
      ) : (
        <p>No recorded progress changes.</p>
      )}
    </div>
  );
}
export { Collections } from "./Shelves";

function UpdateSource({update:u}:{update:{after_total:number;url?:string;chapter_url?:string;reader_pattern?:string}}){
  const label=String(u.after_total);
  for(const raw of [u.chapter_url,u.reader_pattern?.replaceAll("{chapter}",label),u.url]){
    if(!raw?.startsWith("https://"))continue;
    try{
      const url=new URL(raw);
      if(url.username||url.password)continue;
      const chapter=raw!==u.url;
      const host=url.hostname.replace(/^www\./,"");
      return <small><a href={url.href} rel="noopener noreferrer" target="_blank"
        title={chapter?"Open chapter "+label+" on "+host:"View series on "+host}>
        {host==="mangabaka.org"?"MangaBaka":host==="mangadex.org"?"MangaDex":host} ↗</a></small>
    }catch{continue}
  }
  return <small>Catalogue</small>
}

export function Updates() {
  const { data } = useData<
    {
      id: number;
      title: string;
      url?:string; chapter_url?:string; reader_pattern?:string;
      before_total: number;
      after_total: number;
      detected: string;
    }[]
  >("updates");
  return (
    <div className="stack">
      <CalendarBoards releases/>
      <p>
        A higher count can mean a new chapter or a correction. Tap the site name to open the chapter or series.
      </p>
      {data?.length ? (
        <div className="activityList">{data.map((u, i) => (
          <div key={i} className="activityItem">
            <Link to={"/title/" + u.id}>{u.title}</Link>
            <span>{u.before_total} → <b>{u.after_total}</b></span>
            <UpdateSource update={u}/>
            <time dateTime={u.detected}>{eventTime(u.detected)}</time>
          </div>
        ))}</div>
      ) : (
        <Empty>No increases recorded yet.</Empty>
      )}
    </div>
  );
}

function CollectionPicker({entry,pending}:{entry:Entry; pending:boolean}) {
  const {data, isError}=useData<Record<string,number>>("collections");
  const busy=useUI(s=>s.saving);
  const [changes,set]=useState(new Map<string,boolean>());
  const [draft,edit]=useState<string|null>(null);
  const fold=(s:string)=>s.trim().toLowerCase();
  const saved=(entry.shelves||"").split(",").map(s=>s.trim()).filter(Boolean);
  const keys=new Set(saved.map(fold));
  const names=Array.from(new Map([...saved,...Object.keys(data||{})].map(n=>[fold(n),n])).values());
  const checked=(n:string)=>changes.get(fold(n))??keys.has(fold(n));
  const name=draft?.trim()||"";
  const duplicate=names.some(n=>fold(n)===fold(name));
  const disabled=busy||pending||!data;
  async function create(){
    if(disabled||!name||duplicate||name.includes(","))return;
    if(await save("collections",{action:"create",name,ids:[entry.id]},"POST","Collection “"+name+"” created and title added.")) edit(null);
  }
  return <div className="stack collectionPicker" role="group" aria-label="Collections">
    <span>Collections</span>
    <input type="hidden" name="shelves" value={names.filter(checked).join(", ")}/>
    {isError&&<small>Couldn’t load all collections. Your current choices are preserved.</small>}
    {names.length>0&&<div className="row wrap">
      {names.map(n=><button key={n} type="button" disabled={busy||pending} aria-pressed={checked(n)}
        onClick={()=>set(new Map(changes).set(fold(n),!checked(n)))}>{checked(n)?"✓ ":""}{n}</button>)}
    </div>}
    {draft===null?<button type="button" disabled={disabled} onClick={()=>edit("")}>+ New collection</button>:
    <div className="stack">
      <input autoFocus aria-label="New collection name" maxLength={100} placeholder="Collection name" value={draft}
        onChange={ev=>edit(ev.target.value)} onKeyDown={ev=>{
          if(ev.key==="Enter"){ev.preventDefault();void create();}
          if(ev.key==="Escape")edit(null);
        }}/>
      {duplicate?<small role="alert">This collection already exists. Choose it above.</small>:
        name.includes(",")?<small role="alert">Choose a name without commas.</small>:null}
      <div className="row wrap"><button type="button" disabled={disabled||!name||duplicate||name.includes(",")} onClick={create}>Create and add title</button>
      <button type="button" disabled={busy} onClick={()=>edit(null)}>Cancel</button></div>
    </div>}
  </div>;
}
