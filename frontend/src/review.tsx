import {useMoriarty} from "./Moriarty"
import {Jump,QuickSort} from "./BrowseControls";
import AssistedReview from "./AssistedReview";
import { useState } from "react";
import { Link } from "react-router-dom";
import {
  Check,
  Search,
  SkipForward,
  Undo2,
  Unlink,
  Layers,
} from "lucide-react";
import { type Entry, type Page, save, useData, useUI } from "./api";
import { Cover, Empty } from "./library";
import { Discover } from "./discover";
import { Button } from "./components/ui/button";

export function decide(
  e: Entry,
  action: string,
  manga?: number,
  format?: string,
) {
  return save(
    "library/" + e.id + "/match",
    { revision: e.revision, action, manga, format },
    "PUT",
    (
      {
        link: "Match saved",
        unlink: "Match removed",
        skip: "Moved to Later",
        undo: "Match restored",
        confirm: "Match confirmed",
      } as Record<string, string>
    )[action],
  );
}
export function UndoMatch({ e, done }: { e: Entry; done?: () => void }) {
  if (!e.can_undo_match) return null;
  return (
    <button
      className="undoMatch"
      onClick={async () => {
        if (await decide(e, "undo")) done?.();
      }}
    >
      <Undo2 />
      Undo match change
    </button>
  );
}
export function MatchEditor({
  e,
  done,
}: {
  e: Entry;
  done: (changed?: boolean) => void;
}) {
  const [format, choose] = useState(
    e.format || (/\bnovel$/i.test(e.title) ? "novel" : ""),
  );
  const [confirm, ask] = useState(false);
  return (
    <section className="stack panel matchEditor">
      <div className="row between wrap">
        <h2>Change match</h2>
        <button onClick={() => done()}>Close</button>
      </div>
      <p>
        Keep your chapter, history, notes, uploaded art and labels. A new match
        replaces the automatic source. Check any manual list separately.
      </p>
      <div className="row wrap">
        <label>
          Edition
          <select
            aria-label="Edition"
            value={format}
            onChange={(ev) => {
              choose(ev.target.value);
              ask(false);
            }}
          >
            <option value="">All formats</option>
            <option value="novel">Novel</option>
            <option value="manhwa">Manhwa / Webtoon</option>
            <option value="manga">Manga</option>
            <option value="manhua">Manhua</option>
            <option value="other">Other</option>
            <option value="oel">OEL</option>
          </select>
        </label>
        {e.manga ? (
          <button className="danger" onClick={() => ask(true)}>
            <Unlink />
            Unlink match
          </button>
        ) : (
          <Button
            variant="outline"
            disabled={!format || e.edition === format}
            onClick={async () => {
              if (await decide(e, "unlink", undefined, format)) done(true);
            }}
          >
            Save format only
          </Button>
        )}
      </div>
      {confirm && (
        <div className="sourceBox stack small">
          <p>
            Remove the catalogue link and keep this as an unmatched{" "}
            {format || "title"}?
          </p>
          <div className="row wrap">
            <Button
              onClick={async () => {
                if (await decide(e, "unlink", undefined, format)) done(true);
              }}
            >
              Confirm unlink
            </Button>
            <button onClick={() => ask(false)}>Cancel</button>
          </div>
        </div>
      )}
      <Discover target={e} edition={format} done={() => done(true)} />
    </section>
  );
}
function LastDecision({ id, clear }: { id: number; clear: () => void }) {
  const { data } = useData<Entry>("library/" + id);
  return data?.can_undo_match ? (
    <div className="row wrap between sourceBox">
      <small>{data.title}</small>
      <UndoMatch e={data} done={clear} />
    </div>
  ) : null;
}
function InlineMatch({id,done}:{id:number;done:(changed?:boolean)=>void}){
  const {data,isError}=useData<Entry>("library/"+id);
  return data?<MatchEditor e={data} done={done}/>:<section className="stack">
    {isError?"This entry could not be loaded.":"Loading entry…"}
    <button onClick={()=>done()}>Close</button>
  </section>
}
export default function Review() {
  const policy=useMoriarty()
  const [order,sort]=useState("Title"),[asc,direction]=useState(true);
  const [scope, select] = useState("pending"),
    [query, filter] = useState(""),
    [page, go] = useState(0),
    [open, show] = useState<number>(),
    [last, remember] = useState<number>();
  const { data, isError, refetch } = useData<Page>(
    "library?" +
      new URLSearchParams({
        sync_state: scope,
        q: query,
        page: String(page),
        size: "12",
        sort:order,dir:asc?"asc":"desc",
      }),
    20000,
  );
  const busy = useUI((s) => s.saving);
  const done = (id: number) => {
    remember(id);
    show(undefined);
    if (data?.rows.length === 1 && page > 0) go(page - 1);
  };
  return (
    <div className="stack">
      <AssistedReview Editor={InlineMatch} tracked={policy?.personal&&policy.review} external={policy?.external&&policy.personal&&policy.review}/>
      <div className="reviewFilter">
        <label>
          Queue
          <select
            aria-label="Review queue"
            value={scope}
            onChange={(ev) => {
              select(ev.target.value);
              go(0);
              show(undefined);
            }}
          >
            {[
              ["pending", "Needs attention"],
              ["suggested", "Suggested matches"],
              ["missing", "Unlinked"],
              ["waiting", "Checking"],
              ["deferred", "Later"],
              ["matched", "Confirmed"],
              ["", "All titles"],
            ].map(([v, l]) => (
              <option key={v} value={v}>
                {l}
              </option>
            ))}
          </select>
        </label>
        <label>
          Find a title
          <input
            type="search"
            placeholder="Search your list…"
            value={query}
            onChange={(ev) => {
              filter(ev.target.value);
              go(0);
              show(undefined);
            }}
          />
        </label>
      </div>
      <div className="row wrap between">
        <strong>{data?.total ?? "…"} titles</strong>
        <QuickSort label="Review order" order={order} asc={asc} change={(v,a)=>{sort(v);direction(a);go(0);show(undefined)}}/>
        <small>{scope==="waiting"?"Checking · Queued for lookup or waiting to retry.":scope==="suggested"?
          "Suggested · A linked candidate is waiting for your confirmation.":scope==="deferred"?
          "Later · Titles you set aside. These stay out of automatic checks.":"Confirm a suggestion or choose Later to keep moving."}</small>
      </div>
      {last && <LastDecision id={last} clear={() => remember(undefined)} />}
      {isError ? (
        <button onClick={() => refetch()}>Retry loading matches</button>
      ) : !data ? (
        <div className="skeleton" />
      ) : !data.rows.length ? (
        <Empty>
          No titles here.{" "}
          <button
            onClick={() => {
              select("");
              filter("");
              go(0);
            }}
          >
            View all titles
          </button>
        </Empty>
      ) : (
        data.rows.map((e) => (
          <section key={e.id} className="reviewRow panel">
            <div className="reviewSummary">
              <Link to={"/title/" + e.id}>
                <Cover item={e} />
              </Link>
              <div>
                <small>Saved · Ch. {e.chapter || "—"}</small>
                <h3>
                  <Link to={"/title/" + e.id}>{e.title}</Link>
                </h3>
                <div className="reviewCandidate">
                  <Layers />
                  {e.canonical || "No match selected"}
                </div>
                <small>
                  {[
                    e.format,
                    e.authors,
                    e.sync_state === "matched"
                      ? "Confirmed"
                      : e.sync_state === "deferred"
                        ? "Later"
                        : e.sync_state === "queued"
                          ? "Checking"
                          : null,
                  ]
                    .filter(Boolean)
                    .join(" · ")}
                </small>
              </div>
              <div className="row wrap">
                {e.manga && e.sync_state !== "matched" && (
                  <Button
                    disabled={busy}
                    onClick={async () => {
                      if (await decide(e, "confirm")) done(e.id);
                    }}
                  >
                    <Check />
                    Confirm
                  </Button>
                )}
                <Button
                  variant="outline"
                  onClick={() => show(open === e.id ? undefined : e.id)}
                >
                  <Search />
                  {open === e.id
                    ? "Close search"
                    : e.manga
                      ? "Change"
                      : "Find match"}
                </Button>
                {e.sync_state !== "deferred" && e.sync_state !== "matched" && (
                  <button
                    disabled={busy}
                    onClick={async () => {
                      if (await decide(e, "skip")) done(e.id);
                    }}
                  >
                    <SkipForward />
                    Later
                  </button>
                )}
              </div>
            </div>
            {open === e.id && (
              <MatchEditor
                e={e}
                done={(changed) => (changed ? done(e.id) : show(undefined))}
                key={e.id + ":" + e.revision}
              />
            )}
            {open === e.id && last !== e.id && <UndoMatch e={e} />}
          </section>
        ))
      )}
      {data && (page > 0 || data.total > 12) && (
        <div className="row between">
          <button disabled={!page} onClick={() => go(page - 1)}>
            Previous
          </button>
          <Jump page={page+1} pages={Math.ceil(data.total/12)} go={n=>go(n-1)}/>
          <button
            disabled={(page + 1) * 12 >= data.total}
            onClick={() => go(page + 1)}
          >
            Next
          </button>
        </div>
      )}
    </div>
  );
}
