import {stampAt} from "./clock";
import { Newspaper } from "lucide-react";
import { useInfiniteQuery } from "@tanstack/react-query";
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
import {Explain,useMoriarty} from "./Moriarty";
import { resolveCoverage, type Chapter } from "./chapterLinks";
import { SourceChoice, type DestinationPanel } from "./Destinations";
type Feed = {
  destinations?:DestinationPanel|null;
  saved?:EnglishPage;
  enabled: boolean;
  url?: string;
  items: Chapter[];
  readLabels: string[];
  coverage?:string;
  more: boolean;
};
type EnglishPage = { conflicts?:string[]; series?: string; items: Chapter[]; more: boolean };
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
  const [readerPattern, pattern] = useState(e?.reader_pattern || "");
  const [through, setThrough] = useState("");
  const [format, setFormat] = useState("");
  const [position, setPosition] = useState("");
  const saving = useUI((s) => s.saving);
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
          const form = new FormData(ev.currentTarget);
          const chapter = form.get("chapter");
          const result = await save(
            e ? "library/" + e.id + "/details" : "titles",
            {
              ...fields,
              format: e ? undefined : format || null,
              readNow: !e && form.get("intent") === "now",
              genre: e && !looked ? null : fields.genre,
              tags: e && !looked ? null : fields.tags,
              chapter,
              revision: e?.revision,
              art,
              externalCover,
              url,
              readerPattern,
              disabled,
              manual,
            },
            e ? "PUT" : "POST",
            e ? "Updated title" : "Added to library",
          );
          if (!e && result && (typeof result !== "number" || !Number.isSafeInteger(result) || result < 1)) {
            notify("Check your library before trying again.");
            return;
          }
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
              <input name="chapter" maxLength={100} placeholder="Last read" value={position} onChange={ev=>setPosition(ev.target.value)} />
            </label>
            <label>Format
              <select name="format" value={format} onChange={ev=>setFormat(ev.target.value)}>
                <option value="">Automatic</option>
                {["Manga","Manhwa","Manhua","Novel","Other","OEL"].map(name=>
                  <option key={name} value={name.toLowerCase()}>{name}</option>)}
              </select>
            </label>
            {position.trim() && <label>Starting position
              <select name="intent" defaultValue="prior">
                <option value="prior">Save position only</option>
                <option value="now">I read from the start through here today</option>
              </select>
            </label>}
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
                pattern("");
                disable(!disabled);
              }}
            >
              {disabled ? "Use default source" : "Remove source"}
            </button>
          </div>
          <p>
            {disabled
              ? "Release tracking is off."
              : "Paste the series link from NovelUpdates, MADNovels, WEBTOON, MangaUpdates, MangaDex (English) or MangaBaka. For other sites, add chapters by hand."}
          </p>
          {!disabled && <details open={!!e?.reader_pattern}>
            <summary>Chapter reader link (optional)</summary>
            <div className="stack">
              <p>Leave this blank for automatic links. Only fill it in if you want to add missing links yourself.</p>
              <div className="notice" style={{position:"static",overflowWrap:"anywhere"}}>
                Compare the links for chapters 1 and 2. If only the number changes, copy one link and replace the number with <code>{"{chapter}"}</code>.
                <br />Example chapter 1<br /><code>https://example.org/story/ch-1</code>
                <br />What to enter<br /><code>{"https://example.org/story/ch-{chapter}"}</code>
              </div>
              <label>Chapter link format
                <input value={readerPattern} maxLength={1350}
                  placeholder="https://example.org/series/chapter-{chapter}"
                  onChange={ev=>pattern(ev.target.value)}/>
              </label>
              {readerPattern && <small style={{overflowWrap:"anywhere"}} role="status">
                {readerPattern.startsWith("https://") && readerPattern.split("{chapter}").length===2
                  ? "Chapter 50 preview · "+readerPattern.replace("{chapter}", "50")
                  : "Start the link with https:// and use {chapter} once in place of the number."}
              </small>}
              <small>Use public links with plain chapter numbers (1, 2, 3). Existing chapter links stay the same. Clear this field and save to remove your links.</small>
            </div>
          </details>}
          {!disabled && !!manual.trim() && !!url && (
            <div className="notice">Manual chapters are active.{" "}
              <button type="button" onClick={()=>labels("")}>Clear list to use automatic releases</button>
            </div>
          )}
          {!disabled && slug && <>
            <Button type="button" variant="outline" disabled={loading}
              onClick={()=>lookup("https://madnovels.com/novel/"+slug)}>Check MADNovels</Button>
            <small>We’ll look for a translation with a similar link. Check the title before saving. Some chapters may require payment.</small>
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
              <p>If chapters are missing, enter the complete list here, including extras like 2.5. This replaces the list and keeps your reading progress.</p>
              <div className="row wrap">
                <label className="grow">Number chapters from 1 through
                  <input inputMode="numeric" placeholder="e.g. 30" value={through}
                    onChange={ev=>setThrough(ev.target.value)} />
                </label>
                <Button type="button" variant="outline"
                  disabled={!/^[1-9][0-9]{0,4}$/.test(through) || Number(through)>10000}
                  onClick={()=>{
                    if (manual.trim() && !window.confirm("Replace the current draft list with whole chapter numbers?")) return;
                    labels(Array.from({length:Number(through)},(_,i)=>i+1).join(", "));
                  }}>Fill list</Button>
              </div>
              <small>Enter 30 and tap Fill list to create 30 rows. Typing 30 alone below creates just one row. Edit the draft before saving.</small>
              <label>
                Released chapters
                <textarea
                  value={manual}
                  onChange={(ev) => labels(ev.target.value)}
                  placeholder="3, 2.5, 2, 1"
                />
              </label>
              <p>
                Separate chapters with commas or line breaks (up to 10,000). For MangaUpdates or MangaDex, clear the series link first.</p><p>Adding your own list pauses updates from NovelUpdates, MADNovels and WEBTOON. To start again, clear the list, add a supported series link and save.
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
            value={fields.publication==="ongoing"?"releasing":fields.publication}
            onChange={(ev) => set({ ...fields, publication: ev.target.value })}
          >
            <option value="">Use catalogue status</option>
            {Object.entries(publications).filter(([key])=>key!=="ongoing").map(([k, v]) => (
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
        <small>JPEG, WebP or PNG up to 8 MB. Your saved cover is resized and included in JSON and full backups.</small>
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
        <Button disabled={loading || saving}>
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
  if (e.catalogue_ahead || (!e.latest && e.total && e.feed !== "off"))
    return (
      <span
        className={compact ? "miniLatest" : "latestBadge"}
        title={e.latest ? "Catalogue total includes more chapters than the release list ("+e.latest+")." : "Catalogue total only. No verified release number."}
      >
        {compact ? " / "+e.total : "Catalogue total · "+e.total}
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
      {e.latest && e.problem ? " · last known chapter" : ""}
    </span>
  );
}
export function Releases({ e }: { e: Entry }) {
  useEffect(()=>{if(window.location.hash==="#chapters")document.getElementById("chapters")?.scrollIntoView({block:"start"})},[e.id]);
  const policy=useMoriarty();
  const path = "library/" + e.id + "/releases",
    auto = !!e.feed && /^(mu|dex|nu|wt|mad):/.test(e.feed);
  const [edit, show] = useState(false),
    [gaps, showGaps] = useState(false),
    [q, filter] = useState(""),
    [reverse, flip] = useState(false),
    [limit, expand] = useState(100);
  const [loadingMore,loading]=useState(false);
  const { data, isError } = useData<Feed>(path);
  const enabled = data?.enabled;
  useEffect(() => {
    if (enabled && auto && !e.checked && !e.problem)
      request<Feed>(path, "POST", {})
        .then((feed) => {
          client.setQueryData([path], feed);
          void client.invalidateQueries({ queryKey: ["library/" + e.id] });
        })
        .catch(() => notify("Couldn’t check for chapters. Please try again."));
  }, [enabled, auto, e.checked, e.problem, path, e.feed]);
  useEffect(() => {
    void client.invalidateQueries({ queryKey: [path] });
  }, [e.checked, e.feed, path]);
  const stored=data?.saved;
  const covered=stored?.series&&!!data?.items.length&&resolveCoverage(data.items,[stored],false).rows.every(r=>r.readerUrl)
  const supplement = !covered&&!!enabled && e.format !== "novel" &&
    (!!e.feed?.startsWith("mu:") || (!e.feed && (e.manga || 0)>0)) &&
    (!data?.items.length || data.items.some(row=>!row.readerUrl));
  const readers = useInfiniteQuery({
    queryKey: ["english", e.id, e.feed, e.manga, e.format],
    enabled: supplement,
    initialPageParam: 1,
    retry: false,
    staleTime: 30 * 60 * 1000,
    queryFn: ({pageParam})=>request<EnglishPage>("library/"+e.id+"/readers?page="+pageParam,"POST",{}),
    getNextPageParam: (last, pages)=>last.more ? pages.length+1 : undefined,
  });
  const pages = supplement ? readers.data?.pages : undefined;
  const saved=stored;
  const readerSeries = pages?.[0]?.series || saved?.series;
  const primary = data?.items || [];
  const sources=[...(pages||[]),...(saved?[saved]:[])];
  const conflict=sources.some(s=>s.series && s.series!==readerSeries)||!!(saved&&!saved.series);
  const {rows:rawRows,fromSource,added,blocked,disputed,flags,uncertain,english}=
    resolveCoverage(primary,sources,conflict);
  // A supplemental page must never bypass an explicit chapter decision.
  const decisions=new Map(data?.destinations?.decisions.map(d=>[d.label,d]));
  const rows=rawRows.map(row=>decisions.has(row.label)?{...row,readerUrl:decisions.get(row.label)?.url??null}:row);
  const linked=rows.filter(row=>row.readerUrl).length;
  const checking=!!data?.more || (supplement && (readers.isFetching||readers.hasNextPage||readers.isError));
  const gapsOnly=gaps && linked<rows.length;
  useEffect(()=>{showGaps(false)},[e.id,e.feed]);
  useEffect(()=>{
    // For a typical series, cover older chapters without fetching the whole archive.
    if (supplement && readers.hasNextPage && !readers.isFetching && !readers.isError &&
        (pages?.length || 0)<3 && (!primary.length || linked<primary.length))
      void readers.fetchNextPage();
  }, [supplement, readers.hasNextPage, readers.isFetching, readers.isError, pages?.length,
      primary.length, linked, readers.fetchNextPage]);
  const matches = rows.filter((r) =>
      (!gapsOnly||!r.readerUrl) && (r.label + " " + r.title).toLowerCase().includes(q.toLowerCase()),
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
    <section id="chapters" style={{scrollMarginTop:"6rem"}} className="panel stack releases">
      <div className="row between wrap">
        <div>
          <h2>Released chapters</h2>
          <SourceChoice panel={data?.destinations} id={e.id}/>
          {data && <small>Chapter coverage · {data.coverage==="verified"?"Verified list":"Unknown"}</small>}
          {e.feed && /^(nu|mad):/.test(e.feed) &&
            <small>Recent listings only. Older chapters may be missing.</small>}
          <p>
            {link ? (
              <a href={link} target="_blank" rel="noreferrer">
                {provider} <ExternalLink size={14} />
              </a>
            ) : (
              provider
            )}
            {e.checked && " · Checked " + stampAt(e.checked)}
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
                  "Checking for chapters. It can take five minutes for new results to appear.",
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
      <div className={"readstats"+(e.catalogue_ahead ? " higherTotal" : "")}>
        <div>
          Last read<strong>{e.chapter || "—"}</strong>
        </div>
        <div>
          Release list<strong>{e.latest || missing(e)}</strong>
        </div>
        <div>
          Reported total<strong>{e.total ?? "—"}</strong>
        </div>
      </div>
      {e.source_label && e.source_label !== e.latest && (
        <small>Highest chapter in the listed range {e.source_label}</small>
      )}
      {e.catalogue_ahead && e.latest ? (
        <p className="notice">
          The catalogue reports {e.total} chapters. This list reaches {e.latest} and may omit extras or use different numbering.
          Only listed chapters have rows. Your reading progress is separate.
        </p>
      ) : e.source_behind ? (
        <p className="sourceWarning">
          Your progress is ahead of this source. It may use different numbering
          or be missing releases. Check the edition or change the source. Your
          progress is unchanged.
        </p>
      ) : null}
      {e.feed && e.feed !== "off" && !e.catalogue_ahead && (
        <small>The release list shows the highest chapter found at this source. Catalogue totals can include extras.</small>
      )}
      {e.problem && <p>{e.problem}</p>}
      {supplement && <div className="row wrap between englishStatus" aria-live="polite">
        <small>
          {readerSeries && <a href={readerSeries} target="_blank" rel="noreferrer">MangaDex · EN ↗</a>}
          {readerSeries && " · "}
          {readers.isFetching ? "Looking for English chapters…" :
            readers.isError ? "We couldn’t find English links right now. You can still use the chapter list." :
            !readerSeries ? "We couldn’t match an English edition. Add a MangaDex series or chapter link under Edit source & details." :
            !primary.length ? "Showing English chapters until the main list is available." :
            "Only matching chapter labels get links."}
        </small>
        {!readers.isFetching && readers.hasNextPage &&
          <button onClick={()=>void readers.fetchNextPage()}>Find older English links</button>}
        {readers.isError && !readers.hasNextPage &&
          <button onClick={()=>void readers.refetch()}>Try finding links again</button>}
      </div>}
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
            {linked ? linked+" of "+rows.length+" linked · Open a chapter in a new tab. Set progress separately when you finish."
              : !supplement && "No chapter links yet. Add a series or chapter link under Edit source & details."}
            {e.reader_pattern && " Some links use the site you chose. Check the address before opening."}
          </small>
          <details className="caseEvidence">
            <summary>Compare chapter coverage</summary>
            {policy?.review&&policy.personal&&<Explain key={e.id} focus="chapters" subject={e.id}/>}
            <div className="stack small">
              <strong>{linked} of {rows.length} loaded chapters have links</strong>
              <small>{fromSource} from the main list · {added} from English matches</small>
              {blocked.size>0&&<p>Conflicting links for {[...blocked].slice(0,5).join(", ")}{blocked.size>5?" and "+(blocked.size-5)+" more":""}. Choose the edition before relying on these labels.</p>}
              {uncertain?<p>Edition or numbering differs. Extra links are on hold.</p>:
                checking?<p>The list is incomplete. Check older chapters before treating gaps as missing.</p>:
                !english.length&&linked<rows.length&&supplement?<p>No matching English links were found. Check the edition or add a reading source.</p>:null}
              {flags.length>0&&<small>{flags.join(" · ")}. Original labels are preserved.</small>}
              {linked<rows.length&&<div className="row wrap">
                <button type="button" aria-pressed={gapsOnly} onClick={()=>{filter("");expand(100);showGaps(!gapsOnly)}}>
                  {gapsOnly?"Show all chapters":"Show gaps ("+(rows.length-linked)+")"}
                </button>
                <button type="button" onClick={()=>show(true)}>Edit reading source</button>
              </div>}
            </div>
          </details>
          {gapsOnly&&<button onClick={()=>{filter("");showGaps(false)}}>Showing gaps · Clear filter</button>}
          <div className="releaseList" tabIndex={0} aria-label="Chapter list">
            {!matches.length && <p>No match in loaded chapters.</p>}
            {matches.slice(0, limit).map((r) => {
              const decision=decisions.get(r.label);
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
                      rel="noopener noreferrer" title={"Open chapter "+r.label+" on "+new URL(r.readerUrl).hostname+" in a new tab"}>
                      {caption} <ExternalLink size={14}/>
                    </a> : caption}
                  </span>
                  <small>{r.date} {r.readerUrl?"":decision?.ask?
                    <a href={decision.ask} target="_blank" rel="noopener noreferrer">Use {new URL(decision.ask).hostname} once?</a>
                    :decision?"Source unavailable":uncertain||disputed(r.label)||checking?"Unresolved":"Missing link"}
                    <SourceChoice panel={data?.destinations} id={e.id} label={r.label}/>
                  </small>
                  <button
                    disabled={current||e.status==="Dropped"} title={e.status==="Dropped"?"Change status to unlock progress":undefined}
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
                disabled={loadingMore} aria-busy={loadingMore}
                onClick={async () => {
                  if(loadingMore)return;
                  loading(true);
                  try{
                    const next=await request<Feed>(path+"?more=true","POST",{});
                    if(next)client.setQueryData([path],next);
                    else await client.invalidateQueries({queryKey:[path]});
                    expand(n=>n+100);
                    void client.invalidateQueries({queryKey:["library/"+e.id]});
                  }catch{notify("Could not load chapters. Please retry.")}
                  finally{loading(false)}
                }}
              >
                {loadingMore?"Loading chapters…":"Load more chapters"}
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

export function PublicationBadge({ entry }: { entry: Entry }) {
  return (
    <span className="seriesState" title={entry.publication_override ? "Your publication override" : "Series publication status"}>
      <Newspaper aria-hidden="true" /> Publication · {status(entry)}
    </span>
  );
}
