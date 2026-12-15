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
  Heart,
  Upload,
  ArrowRight,
  Undo2,
  Trash2,
  RefreshCw,
  LayoutGrid,
  List,
  Folder,
} from "lucide-react";

import {
  type Comic,
  type Entry,
  type Page,
  type Stats,
  statuses,
  save,
  update,
  useData,
  date,
} from "./api";
import { Button } from "./components/ui/button";
import { Discover } from "./discover";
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
  return item.cover && failed !== item.cover ? (
    <img
      className="cover"
      referrerPolicy="no-referrer"
      loading="lazy"
      src={"/api/covers/" + ("manga" in item ? item.manga : item.id)}
      alt={item.title}
      onError={() => set(item.cover!)}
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
function Favorite({ e }: { e: Entry }) {
  return (
    <button
      type="button"
      title={e.favorite ? "Remove favorite" : "Favorite"}
      onClick={() => update(e, { favorite: !e.favorite })}
    >
      <Heart
        color={e.favorite ? "#ff6096" : undefined}
        fill={e.favorite ? "#ff6096" : "none"}
      />
    </button>
  );
}
function Card({ e }: { e: Entry }) {
  return (
    <article className="book">
      <Link to={"/title/" + e.id}>
        <Cover item={e} />
        <h3>{e.canonical || e.title}</h3>
      </Link>
      <div className="row between">
        <p>Ch. {e.chapter || "—"}</p>
        <Favorite e={e} />
      </div>
      <Stars value={e.rating} rate={(rating) => update(e, { rating })} />
    </article>
  );
}
export function Totals({ s }: { s: Stats }) {
  return (
    <div className="totals">
      {(
        [
          ["Total titles", s.total, BookOpen, "#c682ff"],
          ["Reading", s.reading, Bookmark, "#6bbcfa"],
          ["Completed", s.completed, CheckCircle2, "#58dda6"],
          ["Avg. rating", s.average ?? "—", Star, "#ffc452"],
        ] as const
      ).map(([name, value, Icon, color]) => (
        <div key={name}>
          <Icon color={color} />
          <div>
            <small>{name}</small>
            <strong>{value}</strong>
          </div>
        </div>
      ))}
    </div>
  );
}
export function Dashboard() {
  const { data: s } = useData<Stats>("analytics", 8000),
    { data } = useData<Page>("library?size=6", 8000);
  const { data: recent } = useData<Page>(
    "library?size=6&sort=Last+read&recent=true",
    15000,
  );
  return (
    <div className="stack dashboard">
      <section className="hero">
        <h2>{s?.total ? "Welcome back" : "Build your library"}</h2>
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
          {s.review} {s.review === 1 ? "title needs" : "titles need"} a metadata
          review →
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
    <div className="stack small">
      <div className="row wrap controls">
        <button onClick={() => move("add", -1)}>−1</button>
        <input
          aria-label={"Current chapter for " + e.title}
          maxLength={100}
          value={label}
          onChange={(ev) => set(ev.target.value)}
          onKeyDown={(ev) => {
            if (ev.key === "Enter") move("set");
          }}
        />
        {[1, 5, 10].map((n) => (
          <button key={n} onClick={() => move("add", n)}>
            +{n}
          </button>
        ))}
        <button onClick={() => move("set")}>Set chapter</button>
        <button onClick={() => move("undo")}>
          <Undo2 /> Undo
        </button>
      </div>
      <div className="row wrap">
        <button
          onClick={() => {
            const n = prompt("Increment by an integer");
            if (n && Number.isSafeInteger(Number(n))) move("add", Number(n));
          }}
        >
          Custom increment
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
    </div>
  );
}
type Chapter = { id: number; label: string; is_read: boolean; sort_no: number };
function Records({ e }: { e: Entry }) {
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
              aria-label={"Read " + c.label}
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
            <button onClick={() => set(c)}>Edit</button>
            <button
              title="Remove chapter"
              onClick={() => {
                if (confirm("Remove this chapter record?"))
                  save(path + "?key=" + c.id, undefined, "DELETE");
              }}
            >
              <Trash2 />
            </button>
          </div>
        ))}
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
          <input
            required
            name="label"
            aria-label="Chapter label"
            placeholder="Label"
            defaultValue={edit?.label}
          />
          <input
            name="order"
            aria-label="Sort order"
            type="number"
            defaultValue={edit?.sort_no ?? data.length + 1}
          />
          <label>
            <input
              name="read"
              type="checkbox"
              defaultChecked={!!edit?.is_read}
            />{" "}
            Read
          </label>
          <button>{edit ? "Update record" : "Add record"}</button>
        </form>
      </div>
    </details>
  );
}
export function Library({ mode }: { mode: string }) {
  const [table, showTable] = useState(false);
  const [params] = useSearchParams(),
    [q, setQ] = useState(params.get("q") || ""),
    [filters, set] = useState<Record<string, string>>({
      genres: params.get("genres") || "",
      tags: params.get("tags") || "",
      shelves: params.get("shelves") || "",
    }),
    [page, num] = useState(0),
    [list, view] = useState(false),
    [selected, select] = useState<number[]>([]);
  useEffect(() => {
    setQ(params.get("q") || "");
    set({
      genres: params.get("genres") || "",
      tags: params.get("tags") || "",
      shelves: params.get("shelves") || "",
    });
    num(0);
  }, [params]);
  useEffect(() => {
    const t = setTimeout(() => {
      set((f) => ({ ...f, q }));
      num(0);
    }, 300);
    return () => clearTimeout(t);
  }, [q]);
  const [bulkRating, chooseRating] = useState("4.5");
  const chapters = mode === "chapters",
    size = chapters ? 12 : 24;
  const url =
    "library?" +
    new URLSearchParams({
      ...filters,
      page: String(page),
      size: String(size),
      favorite: String(mode === "favorites"),
      sync_state: mode === "review" ? "review" : "",
    });
  const { data, isError } = useData<Page>(url, 12000);
  useEffect(() => select([]), [url]);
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
        {filter("status", "All statuses", statuses)}
        {filter("format", "All formats", [
          "manga",
          "manhwa",
          "manhua",
          "oel",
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
        {filter("sort", "Newest", [
          "Title",
          "Rating",
          "Chapter",
          "Last read",
          "Modified",
        ])}
        {!chapters && (
          <button
            title="Change view"
            onClick={() => {
              showTable(false);
              view(!list);
            }}
          >
            {list ? <LayoutGrid /> : <List />}
          </button>
        )}
        {mode === "library" && (
          <button onClick={() => showTable(!table)}>
            {table ? "Cards" : "Table"}
          </button>
        )}
      </div>
      <div className="row between wrap">
        <p>
          {data?.total ?? "…"} titles{" "}
          {filters.shelves && " · " + filters.shelves}
        </p>
        {chapters && (
          <>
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
        <p>Could not load your library.</p>
      ) : !data ? (
        <div className="skeleton" />
      ) : !data.total ? (
        <Empty>
          {mode === "review"
            ? "No matches awaiting review."
            : "No titles found."}
        </Empty>
      ) : table ? (
        <div className="overflow-x-auto">
          <table>
            <thead>
              <tr>
                {[
                  "Title",
                  "Chapter",
                  "Total",
                  "Status",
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
                  <td>{e.chapter || "—"}</td>
                  <td>{e.total ?? "—"}</td>
                  <td>{e.status}</td>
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
                {e.status} · Ch. {e.chapter || "—"}{" "}
                {e.total ? " / " + e.total : ""} · Last read {date(e.last_read)}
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
            <Favorite e={e} />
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
          {page + 1} / {Math.ceil(data.total / size)}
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
    nav = useNavigate(),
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
  return (
    <div className="stack">
      <Link to="/library">← My Library</Link>
      <div className="detail">
        <div>
          <Cover item={e} />
        </div>
        <div className="stack">
          <div className="row between">
            <h1>{e.canonical || e.title}</h1>
            <Favorite e={e} />
          </div>
          <p>
            {[
              e.format,
              e.publication,
              e.authors,
              e.community ? "Community " + e.community + "/100" : "",
              e.total ? e.total + " total chapters" : "",
            ]
              .filter(Boolean)
              .join(" · ") || "Metadata " + e.sync_state}
          </p>
          <Stars value={e.rating} rate={(rating) => update(e, { rating })} />
          <h3>Current chapter</h3>
          <Progress e={e} />
          <Records e={e} />
          <div className="row wrap">
            <Button variant="outline" onClick={() => set(!match)}>
              {match ? "Close matches" : "Review match"}
            </Button>
            <button
              onClick={() =>
                save("library/" + id + "/sync", {}, "POST", "Refresh queued")
              }
            >
              <RefreshCw /> Refresh
            </button>
            {e.url && (
              <a href={e.url} target="_blank" rel="noreferrer">
                MangaBaka ↗
              </a>
            )}
          </div>
        </div>
      </div>
      {match && <Discover target={e} done={() => set(false)} />}
      <div id="labels">
        <LabelEditor e={e} key={e.id} />
      </div>
      {e.summary && (
        <section className="panel stack">
          <h2>Synopsis</h2>
          <p>{e.summary}</p>

          <details>
            <summary>Other names</summary>
            {e.aliases}
          </details>
        </section>
      )}
      <form
        className="panel stack"
        onSubmit={(ev) => {
          ev.preventDefault();
          update(e, Object.fromEntries(new FormData(ev.currentTarget)));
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
            <select name="status" defaultValue={e.status}>
              {statuses.map((s) => (
                <option key={s}>{s}</option>
              ))}
            </select>
          </label>
        </div>
        <label>
          Collections
          <input
            name="shelves"
            defaultValue={e.shelves || ""}
            placeholder="Favorites, Murim, Weekend reads"
          />
        </label>
        <label>
          Notes
          <textarea name="notes" defaultValue={e.notes || ""} />
        </label>
        <p>
          Added {date(e.added)} · Modified {date(e.modified)}
        </p>
        <div className="row between">
          <Button>Save details</Button>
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
      <h2>Reading history</h2>
      <HistoryPage id={e.id} />
    </div>
  );
}
export function HistoryPage({ id }: { id?: number }) {
  const { data } = useData<
    {
      id: number;
      entry_id: number;
      title: string;
      previous: string;
      current_label: string;
      source: string;
      happened: string;
    }[]
  >("history" + (id ? "?id=" + id : ""));
  return (
    <div>
      {data?.length ? (
        data.map((h) => (
          <div className="history row wrap between" key={h.id}>
            <Link to={"/title/" + h.entry_id}>{h.title}</Link>
            <span>
              {h.previous || "—"} → {h.current_label || "—"}
            </span>
            <p>
              {h.source} · {date(h.happened)}
            </p>
          </div>
        ))
      ) : (
        <p>No recorded progress changes.</p>
      )}
    </div>
  );
}
export function Collections() {
  const { data } = useData<Stats>("analytics");
  return (
    <div className="stack">
      <p>
        Add a title to multiple collections by entering comma-separated names in
        its personal details.
      </p>
      {data?.collections.map((c) => (
        <Link
          className="panel"
          key={c}
          to={"/library?shelves=" + encodeURIComponent(c)}
        >
          <Folder />
          {c}
        </Link>
      ))}
    </div>
  );
}

export function Updates() {
  const { data } = useData<
    {
      id: number;
      title: string;
      before_total: number;
      after_total: number;
      detected: string;
    }[]
  >("updates");
  return (
    <div className="stack">
      <p>
        Changes in MangaBaka’s reported chapter totals. These can include
        catalogue corrections.
      </p>
      {data?.length ? (
        data.map((u, i) => (
          <div key={i} className="row wrap between panel">
            <Link to={"/title/" + u.id}>{u.title}</Link>
            <b>
              {u.before_total} → {u.after_total}
            </b>
            <p>{date(u.detected)}</p>
          </div>
        ))
      ) : (
        <Empty>No increases recorded yet.</Empty>
      )}
    </div>
  );
}
