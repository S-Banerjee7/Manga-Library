import { useState, useRef, useEffect } from "react";
import { useNavigate } from "react-router-dom";
import {
  X,
  RefreshCw,
  ArrowDownUp,
  Check,
  ExternalLink,
  SquarePen,
} from "lucide-react";
import { Button } from "./components/ui/button";
import { Photo } from "./controls";
import {
  type Entry,
  request,
  notify,
  save,
  useData,
  useUI,
  client,
} from "./api";
import type { Index } from "./genres";

export const publications: Record<string, string> = {
  releasing: "Ongoing",
  ongoing: "Ongoing",
  completed: "Finished",
  hiatus: "Hiatus",
  cancelled: "Cancelled",
  upcoming: "Upcoming",
  unknown: "Unknown",
};
export const status = (e: Entry) =>
  publications[e.publication || ""] || e.publication || "Unknown";
type Chapter = { readerUrl?: string | null; label: string; title: string; date: string };
type Feed = {
  enabled: boolean;
  url?: string;
  items: Chapter[];
  readLabels: string[];
  more: boolean;
};
type Lookup = {
  title: string;
  genre?: string;
  tags?: string;
  publication?: string;
  summary?: string;
  manga?: number;
  externalCover?: string;
};

export function TitleDialog({
  e,
  initial = "",
  close,
}: {
  e?: Entry;
  initial?: string;
  close: () => void;
}) {
  const ref = useRef<HTMLDialogElement>(null),
    nav = useNavigate();
  const [art, choose] = useState<string>(),
    [externalCover, cover] = useState(e?.external_cover || "");
  const [url, source] = useState(e?.source_url || ""),
    [disabled, disable] = useState(e?.feed === "off");
  const [manual, labels] = useState(initial),
    [loading, busy] = useState(false);
  const [fields, set] = useState<Lookup>({
    title: e?.title || "",
    genre: e?.genres || "",
    tags: e?.tags || "",
    publication: e?.publication_override || "",
    summary: e?.summary_override || "",
    manga: e?.manga || undefined,
  });
  const [looked, loaded] = useState(false);
  const { data } = useData<Index>("labels");
  const message = useUI((s) => s.message);
  useEffect(() => {
    ref.current?.showModal();
  }, []);
  const [pasted, paste] = useState("");
  const slug = url.match(/^https:\/\/(?:www\.)?novelupdates\.com\/series\/([a-z0-9_-]+)/i)?.[1];
  async function importListing() {
    try {
      const hit = await request<Lookup & {manual:string}>("sources/listing","POST",{text:pasted});
      labels(hit.manual);
      set(old=>({...old, title:old.title || hit.title, summary:hit.summary || old.summary,
        genre:hit.genre || old.genre, tags:hit.tags || old.tags}));
      loaded(true);
      notify("Review the imported details and manual chapters before saving.");
    } catch (error) {notify((error as Error).message);}
  }
  async function lookup(alternative?:string) {
    busy(true);
    try {
      const hit = await request<Lookup>("sources/lookup", "POST", { url:alternative || url });
      if (!hit.title) throw Error("No matching series found.");
      if (alternative) source(alternative);
      set((old) => ({
        ...old,
        ...hit,
        title: old.title || hit.title,
        publication: hit.publication || old.publication,
        summary: hit.summary || old.summary,
      }));
      if (hit.externalCover) cover(hit.externalCover);
      loaded(true);
      notify("Loaded " + hit.title + ". Check details before saving.");
    } catch (error) {
      notify((error as Error).message);
    } finally {
      busy(false);
    }
  }
  return (
    <dialog className="titleDialog" ref={ref} onCancel={close}>
      <form
        className="stack"
        onSubmit={async (ev) => {
          ev.preventDefault();
          const chapter = new FormData(ev.currentTarget).get("chapter");
          const result = await save(
            e ? "library/" + e.id + "/details" : "titles",
            {
              ...fields,
              genre: e && !looked ? null : fields.genre,
              tags: e && !looked ? null : fields.tags,
              chapter,
              revision: e?.revision,
              art,
              externalCover,
              url,
              disabled,
              manual,
            },
            e ? "PUT" : "POST",
            e ? "Updated title" : "Added to library",
          );
          if (result) {
            close();
            if (!e) nav("/title/" + result);
          }
        }}
      >
        <div className="row between">
          <h2>{e ? "Edit source & details" : "Add title"}</h2>
          <button type="button" aria-label="Close" onClick={close}>
            <X />
          </button>
        </div>
        {message && <p className="notice">{message}</p>}
        {!e && (
          <div className="fieldpair">
            <label>
              Title
              <input
                required
                autoFocus
                maxLength={500}
                value={fields.title}
                onChange={(ev) => set({ ...fields, title: ev.target.value })}
                placeholder="Series name"
              />
            </label>
            <label>
              Current chapter
              <input name="chapter" maxLength={100} placeholder="Last read" />
            </label>
          </div>
        )}
        <div className="sourceBox stack small">
          <label>
            Series link
            <input
              type="url"
              placeholder="https://…"
              disabled={disabled}
              value={url}
              onChange={(ev) => source(ev.target.value)}
            />
          </label>
          <div className="row wrap between">
            <Button
              type="button"
              variant="outline"
              disabled={!url || loading || disabled}
              onClick={()=>lookup()}
            >
              {loading ? "Looking up…" : "Load details"}
            </Button>
            <button
              type="button"
              onClick={() => {
                source("");
                labels("");
                disable(!disabled);
              }}
            >
              {disabled ? "Use default source" : "Remove source"}
            </button>
          </div>
          <p>
            {disabled
              ? "Release tracking is off."
              : "Paste a NovelUpdates or MADNovels series, WEBTOON series list, MangaUpdates, MangaDex (English) or MangaBaka link. Other sites support manual lists."}
          </p>
          {!disabled && slug && <>
            <Button type="button" variant="outline" disabled={loading}
              onClick={()=>lookup("https://madnovels.com/novel/"+slug)}>Try MADNovels feed</Button>
            <small>Checks the same slug for a translated edition. Confirm the title before saving. Listings may include premium chapters.</small>
          </>}
          {!disabled && (slug || url.includes("madnovels.com/novel/")) &&
            <details>
              <summary>Import copied novel listing</summary>
              <div className="stack">
                <p>Copy visible text from the NovelUpdates title through Latest Release, or just the release table. This replaces the manual list with chapter labels found in the text.</p>
                <textarea aria-label="Copied novel listing" value={pasted} maxLength={80000} onChange={ev=>paste(ev.target.value)} />
                <Button type="button" disabled={!pasted.trim()} onClick={importListing}>Read listing</Button>
              </div>
            </details>}
          {!disabled && (
            <details open={!!initial || !!manual && !!pasted}>
              <summary>Manual chapter list</summary>
              <label>
                Released chapters
                <textarea
                  value={manual}
                  onChange={(ev) => labels(ev.target.value)}
                  placeholder="3, 2.5, 2, 1"
                />
              </label>
              <p>
                Use commas or new lines. For NovelUpdates, MADNovels and WEBTOON, a manual
                list takes priority. Clear this list to resume automatic checks.
              </p>
            </details>
          )}
        </div>
        {(!e || looked) && (
          <>
            <datalist id="knownGenres">
              {data?.genres.map((t) => (
                <option key={t.name}>{t.name}</option>
              ))}
            </datalist>
            <div className="fieldpair">
              <label>
                Genre
                <input
                  aria-label="Genre"
                  list="knownGenres"
                  maxLength={150}
                  value={fields.genre}
                  placeholder="Choose one"
                  onChange={(ev) => set({ ...fields, genre: ev.target.value })}
                />
              </label>
              <label>
                Tags
                <input
                  value={fields.tags}
                  placeholder="Magic, Adventure"
                  onChange={(ev) => set({ ...fields, tags: ev.target.value })}
                />
              </label>
            </div>
            {e && (
              <p>Saving these labels replaces your current genre and tags.</p>
            )}
          </>
        )}
        <label>
          Publication status
          <select
            value={fields.publication}
            onChange={(ev) => set({ ...fields, publication: ev.target.value })}
          >
            <option value="">Use catalogue status</option>
            {Object.entries(publications).map(([k, v]) => (
              <option key={k} value={k}>
                {v}
              </option>
            ))}
          </select>
        </label>
        <label>
          Plot summary
          <textarea
            rows={3}
            maxLength={14000}
            value={fields.summary}
            placeholder={
              e?.summary ||
              "Add a synopsis or leave blank for catalogue details."
            }
            onChange={(ev) => set({ ...fields, summary: ev.target.value })}
          />
        </label>
        <Photo label="Cover art" choose={choose} />
        {art && <img width={80} src={art} alt="New cover" />}
        {(art || e?.has_art || externalCover) && (
          <button
            type="button"
            onClick={() => {
              choose("");
              cover("");
            }}
          >
            Use catalogue cover
          </button>
        )}
        <Button disabled={loading}>
          {e ? "Save source & details" : "Add to library"}
        </Button>
      </form>
    </dialog>
  );
}

function missing(e: Entry) {
  return e.feed === "off"
    ? "Off"
    : !e.feed
      ? "No source"
      : e.problem
        ? "Check failed"
        : !e.checked
          ? "Checking…"
          : "Unlisted";
}
export function Latest({
  e,
  compact = false,
}: {
  e: Entry;
  compact?: boolean;
}) {
  if (!e.latest && e.total && e.feed !== "off")
    return (
      <span
        className={compact ? "miniLatest" : "latestBadge"}
        title="Catalogue total only. No verified release number."
      >
        {compact ? " · " : ""}Reported total · {e.total}
      </span>
    );
  const behind = e.source_behind;
  return (
    <span
      className={
        (compact ? "miniLatest" : "latestBadge") + (behind ? " behind" : "")
      }
      title={
        behind
          ? "Your saved chapter is ahead of this source"
          : e.source_label
            ? "Highest listed · " + e.source_label
            : "Latest release"
      }
    >
      {compact ? (e.latest ? " / " : " · ") : "Latest · "}
      {e.latest || missing(e)}
      {behind ? " ↓" : ""}
      {e.latest && e.problem ? " · cached" : ""}
    </span>
  );
}
export function Releases({ e }: { e: Entry }) {
  const path = "library/" + e.id + "/releases",
    auto = !!e.feed && /^(mu|dex|nu|wt|mad):/.test(e.feed);
  const [edit, show] = useState(false),
    [q, filter] = useState(""),
    [reverse, flip] = useState(false),
    [limit, expand] = useState(100);
  const { data, isError } = useData<Feed>(path);
  const enabled = data?.enabled;
  useEffect(() => {
    if (enabled && auto && !e.checked && !e.problem)
      request<Feed>(path, "POST", {})
        .then((feed) => {
          client.setQueryData([path], feed);
          void client.invalidateQueries({ queryKey: ["library/" + e.id] });
        })
        .catch(() => notify("Could not queue release check."));
  }, [enabled, auto, e.checked, e.problem, path, e.feed]);
  useEffect(() => {
    void client.invalidateQueries({ queryKey: [path] });
  }, [e.checked, e.feed, path]);
  const rows = data?.items || [],
    matches = rows.filter((r) =>
      (r.label + " " + r.title).toLowerCase().includes(q.toLowerCase()),
    );
  if (reverse) matches.reverse();
  const readLabels = new Set(data?.readLabels);
  const link = data?.url || e.source_url;
  const provider = e.feed?.startsWith("mad:") ? "MADNovels" : e.feed?.startsWith("nu:") ? "NovelUpdates"
    : e.feed?.startsWith("wt:") ? "WEBTOON"
    : e.feed?.startsWith("mu:")
    ? "MangaUpdates"
    : e.feed?.startsWith("dex:")
      ? "MangaDex · EN"
      : e.feed === "off"
        ? "Tracking off"
        : e.feed
          ? "Manual list"
          : "No source yet";
  return (
    <section className="panel stack releases">
      <div className="row between wrap">
        <div>
          <h2>Released chapters</h2>
          {e.feed && /^(nu|wt|mad):/.test(e.feed) &&
            <small>Recent listings only. Older chapters may be missing.</small>}
          <p>
            {link ? (
              <a href={link} target="_blank" rel="noreferrer">
                {provider} <ExternalLink size={14} />
              </a>
            ) : (
              provider
            )}
            {e.checked && " · Checked " + new Date(e.checked).toLocaleString()}
          </p>
        </div>
        <div className="row wrap">
          {auto && enabled && (
            <button
              onClick={() =>
                save(
                  path,
                  {},
                  "POST",
                  "Check requested. Recent results are cached for five minutes.",
                )
              }
            >
              <RefreshCw />
              Check releases
            </button>
          )}
          <Button
            variant="outline"
            disabled={!!e.feed?.startsWith("local:") && !data}
            onClick={() => show(true)}
          >
            <SquarePen />
            Edit source & details
          </Button>
        </div>
      </div>
      <div className="readstats">
        <div>
          Last read<strong>{e.chapter || "—"}</strong>
        </div>
        <div>
          Latest listed<strong>{e.latest || missing(e)}</strong>
        </div>
        <div>
          Reported total<strong>{e.total ?? "—"}</strong>
        </div>
      </div>
      {e.source_label && e.source_label !== e.latest && (
        <small>Highest chapter in the listed range {e.source_label}</small>
      )}
      {e.source_behind ? (
        <p className="sourceWarning">
          Your progress is ahead of this source. It may use different numbering
          or be missing releases. Check the edition or change the source. Your
          progress is unchanged.
        </p>
      ) : null}
      {e.feed && e.feed !== "off" && (
        <small>
          Latest is the highest chapter in the loaded releases. The catalogue
          total can include extras or a different edition.
        </small>
      )}
      {e.problem && <p>{e.problem}</p>}
      {isError ? (
        <p>Could not load the list. Try again.</p>
      ) : !data ? (
        <div className="skeleton" />
      ) : rows.length ? (
        <>
          <div className="row between">
            <input
              type="search"
              placeholder="Find a chapter…"
              aria-label="Find chapter"
              value={q}
              onChange={(ev) => {
                filter(ev.target.value);
                expand(100);
              }}
            />
            <button onClick={() => flip(!reverse)}>
              <ArrowDownUp />
              {reverse ? "Ascending" : "Descending"}
            </button>
          </div>
          <small>
            {rows.some(r=>r.readerUrl)
              ? "Linked chapters open the reader in a new tab. Set progress separately when you finish."
              : "No chapter links in this list. For direct links, choose a MangaDex title, English WEBTOON list or MADNovels series in Edit source & details."}
          </small>
          <div className="releaseList" tabIndex={0} aria-label="Chapter list">
            {!matches.length && <p>No match in loaded chapters.</p>}
            {matches.slice(0, limit).map((r) => {
              const current = e.chapter === r.label;
              const read = current || readLabels.has(r.label);
              const caption = <>{read && <Check size={14} />} Ch. {r.label}{r.title && " · " + r.title}</>;
              return (
                <div
                  key={r.label}
                  className={"releaseRow " + (current ? "current" : "")}
                >
                  <span>
                    {r.readerUrl ? <a href={r.readerUrl} className="readChapter" target="_blank"
                      rel="noopener noreferrer" title={"Open chapter "+r.label+" on "+provider+" in a new tab"}>
                      {caption} <ExternalLink size={14}/>
                    </a> : caption}
                  </span>
                  <small>{r.date}</small>
                  <button
                    disabled={current}
                    onClick={() =>
                      save(
                        "progress",
                        [
                          {
                            id: e.id,
                            revision: e.revision,
                            action: "set",
                            label: r.label,
                          },
                        ],
                        "POST",
                        "Progress updated",
                      )
                    }
                  >
                    {current ? "Last read" : "Set progress"}
                  </button>
                </div>
              );
            })}
          </div>
          {matches.length > limit ? (
            <button onClick={() => expand(limit + 100)}>Show more</button>
          ) : (
            data.more &&
            enabled && (
              <Button
                variant="outline"
                onClick={async () => {
                  if (await save(path + "?more=true", {}, "POST", ""))
                    expand(limit + 100);
                }}
              >
                Load more chapters
              </Button>
            )
          )}
        </>
      ) : (
        <p>
          {auto
            ? !enabled
              ? "Online tracking is disabled."
              : !e.checked && !e.problem
                ? "Waiting for the first release check…"
                : "No numbered chapters returned by this source."
            : "Select a source or enter released chapters in Edit source & details."}
        </p>
      )}
      {edit && (
        <TitleDialog
          e={e}
          close={() => show(false)}
          initial={auto ? "" : rows.map((r) => r.label).join(", ")}
        />
      )}
    </section>
  );
}
