import {AskButton} from "./Moriarty";
import { useInfiniteQuery } from "@tanstack/react-query";
import { DatabasePanel } from "./Database";
import { Recovery } from "./Recovery";
import { decide } from "./review";
import { DiscoveryTile, type CardData } from "./feeds";
import { useState, useRef } from "react";
import { Link } from "react-router-dom";
import { Plus, RefreshCw, ThumbsUp, ThumbsDown, EyeOff, Download } from "lucide-react";
import { type Entry, type Comic, request, useData, useUI, save, update, notify } from "./api";
import { Button } from "./components/ui/button";
import { Cover, Empty } from "./library";
type Search = { online: boolean; hits: { comic: Comic; provider?:string; confidence: number }[] };
export function Discover({
  picks = false,
  target,
  edition,
  done,
}: {
  picks?: boolean;
  target?: Entry;
  edition?: string;
  done?: () => void;
}) {
  const [q, set] = useState(
      (target?.canonical || target?.title || "").replace(
        /\s+(novel|webtoon|manhwa|manhua|manga)$/i,
        "",
      ),
    ),
    [preferred, filter] = useState("");
  const format = edition ?? preferred;
  const { data, isError } = useData<Search>(
    "explore?q=" + encodeURIComponent(q), undefined, !picks,
  );
  const hits = (data?.hits || []).filter((x) => !format || x.comic.format === format);
  const ids = hits.map((x) => x.comic.id).join(",");
  const { data: cards } = useData<CardData[]>(
    "discover/cards?ids=" + ids,
    undefined,
    !!ids && !target,
  );
  return (
    <div className="stack">
      {target && <h2>Match “{target.title}”</h2>}
      <div className="row wrap">
        {!picks && (
          <form
            className="row grow"
            onSubmit={(ev) => {
              ev.preventDefault();
              set(String(new FormData(ev.currentTarget).get("q")).trim());
            }}
          >
            <input
              name="q"
              defaultValue={q}
              placeholder="Title or MangaBaka link"
              aria-label="Search for a title"
            />
            <Button>Search</Button>
          </form>
        )}
        {!target && (
          <select
            aria-label="Filter format"
            value={format}
            onChange={(e) => filter(e.target.value)}
          >
            <option value="">All formats</option>
            <option>manga</option>
            <option>manhwa</option>
            <option>manhua</option>
            <option>novel</option>
          </select>
        )}
      </div>
      <p>
        {picks
          ? "These suggestions use your ratings, favorites, genres, tags, authors and preferred formats. A higher score means a closer match."
          : data && !data.online
            ? "Showing titles from earlier searches while we’re offline."
            : q
              ? "Check the format and author before choosing a match."
              : "Popular on MangaBaka"}
      </p>
      {target && q && !/^https?:/i.test(q) && <details>
        <summary>Look up another name</summary>
        <p>Opening a site shares this search with it. Try a name you find here in the search box above.</p>
        <div className="row wrap">
          <a target="_blank" rel="noreferrer" href={"https://www.mangaupdates.com/series?search=" + encodeURIComponent(q)}>MangaUpdates ↗</a>
          <a target="_blank" rel="noreferrer" href={"https://www.wikidata.org/wiki/Special:Search?search="+encodeURIComponent(q)}>Wikidata ↗</a>
          <a target="_blank" rel="noreferrer" href={"https://openlibrary.org/search?q="+encodeURIComponent(q)}>Open Library ↗</a>
          <a target="_blank" rel="noreferrer" href={"https://anilist.co/search/manga?search=" + encodeURIComponent(q)}>AniList ↗</a>
          <a target="_blank" rel="noreferrer" href={"https://www.novelupdates.com/?post_type=seriesposts&s=" + encodeURIComponent(q)}>Novel Updates ↗</a>
        </div>
      </details>}
      {picks ? <Picks key={format} format={format} /> : isError ? (
        <Empty>Could not load the catalogue.</Empty>
      ) : !data ? (
        <div className="skeleton" />
      ) : !hits.length ? (
        <Empty>
          No matches found. Try another name or select All formats.
        </Empty>
      ) : (
        <div className={target ? "matchResults" : "gridbooks"}>
          {hits.map(({ comic: c, provider, confidence }) => {
            const card = cards?.find((x) => x.comic.id === c.id);
            return (
              <div className="stack small" key={c.id}>
                {target ? (
                  <article className="book stack small">
                    <a
                      href={c.url || undefined}
                      target="_blank"
                      rel="noreferrer"
                    >
                      <Cover item={c} />
                      <h3>{c.title}</h3>
                    </a>
                    <p>
                      <span className="editionBadge">{provider||"Source unknown"}</span> {c.format} {confidence ? " · " + confidence + "/100" : ""}
                    </p>
                    <p>{c.reason || c.authors || c.genres}</p>
                    {c.aliases && <details>
                      <summary>Other names</summary>
                      <p dir="auto">{c.aliases}</p>
                    </details>}
                    <details>
                      <summary>Synopsis</summary>
                      <p>{c.summary || "Unavailable"}</p>
                    </details>
                    <Button
                      onClick={async () => {
                        if (await decide(target, "link", c.id)) done?.();
                      }}
                    >
                      Use match
                    </Button>
                  </article>
                ) : card ? (
                  <DiscoveryTile
                    card={card}
                  />
                ) : (
                  <div className="skeleton" />
                )}
              </div>
            );
          })}
        </div>
      )}
      {!target && <Link to="/library">My Library →</Link>}
    </div>
  );
}
type Batch = { needsPreferences?:boolean; items: Comic[]; more: boolean };
function Picks({format}: {format:string}) {
  const [round, restart] = useState(0);
  const picks = useInfiniteQuery({
    // Keep the order stable on bookmark/feedback writes. Cards refresh independently.
    queryKey: ["explore/picks",format,round],
    initialPageParam: {page:0, seen:[] as number[]},
    queryFn: ({pageParam}) => request<Batch>("recommendations/more","POST",{format,...pageParam}),
    getNextPageParam: (last,pages) => {
      const seen = pages.flatMap(batch=>batch.items.map(item=>item.id));
      return last.more && seen.length<=6000 && pages.length<=10000
        ? {page:pages.length,seen} : undefined;
    },
    staleTime: Infinity,
    gcTime: 0,
  });
  const batches = picks.data?.pages || [];
  if (batches[0]?.needsPreferences) return <section className="panel stack">
    <h2>What do you love to read?</h2>
    <p>Favourite a title in Discover or give a story you enjoyed four or five stars in your library. We’ll use those choices to find your first matches.</p>
    <div className="row wrap"><Link to="/discover/manga">Explore titles →</Link><Link to="/library">My Library →</Link></div>
  </section>;
  return <>
    <div><AskButton personal initial={"My picks "+format} label="Explain my picks"/></div>
    {picks.isPending && <div className="skeleton" />}
    {batches.length>0 && <div className="gridbooks">
      {batches.map((batch,index)=><PickCards key={round+"-"+index} items={batch.items}/>)}
    </div>}
    <div className="stack small">
      <small role="status">
        {picks.isError ? "Could not load recommendations. Please retry."
          : picks.isFetching ? "Finding recommendations…"
          : !picks.hasNextPage ? "No more matches right now. Refresh later or try another format."
          : !batches.at(-1)?.items.length ? "No new matches here. Try the next page." : ""}
      </small>
      <div className="row wrap">
        {picks.hasNextPage && <Button disabled={picks.isFetching} onClick={()=>void picks.fetchNextPage()}>
          <Plus /> {picks.isFetchNextPageError ? "Retry more picks" : "Load more picks"}
        </Button>}
        <Button disabled={picks.isFetching} variant="outline" onClick={()=>{
          restart(n=>n+1);
          window.scrollTo(0,0);
        }}><RefreshCw /> Refresh picks</Button>
      </div>
    </div>
  </>;
}

function PickCards({items}: {items:Comic[]}) {
  const ids = items.map(c=>c.id).join(",");
  const cards = useData<CardData[]>("discover/cards?ids="+ids,undefined,!!ids);
  const [acted, setActed] = useState<number[]>([]);
  if (cards.isError) return <button onClick={()=>void cards.refetch()}>Retry loading cards</button>;
  return <>{items.map(c=>{
    if (acted.includes(c.id)) return null;
    const card = cards.data?.find(x=>x.comic.id===c.id);
    if (!card) return cards.isPending ? <div key={c.id} className="skeleton"/> : null;
    return <div className="stack small" key={c.id}>
      <DiscoveryTile card={card} reason={c.reason}/>
      <div className="row between">
        {([["like",ThumbsUp],["dislike",ThumbsDown],["hide",EyeOff]] as const).map(([name,Icon])=>
          <button key={name} title={name} aria-label={name+" "+c.title} onClick={async()=>{
            if (await save("feedback/"+c.id+"?reaction="+name,{})) setActed(list=>[...list,c.id]);
          }}><Icon /></button>)}
      </div>
    </div>;
  })}</>;
}

export function Backup() {
  const file = useRef<HTMLInputElement>(null);
  const [locked, lock] = useState(false);
  const saving = useUI(s=>s.saving);
  const clear = () => {set(null); if(file.current) file.current.value="";};
  const admin = useData<{ role: string }>("me").data?.role === "ADMIN";
  const [backup, set] = useState<{
    version: number;
    entries: unknown[];
    history: unknown[];
    chapters: unknown[];
  } | null>(null);
  return (
    <div className="stack">
      {admin && <DatabasePanel />}
      <section className="panel stack">
        <h2>Export your library</h2>
        <p>
          Choose <strong>JSON</strong> to back up your library, including notes, ratings, bookmarks, collections and reading history.
          Choose <strong>CSV</strong> for a spreadsheet with catalogue links or <strong>TXT</strong> for your saved names in alphabetical order with current chapters. Importing CSV or TXT only brings in titles and chapters.
        </p>
        <div className="row wrap">
          {["json", "csv", "txt"].map((f) => (
            <Button asChild key={f}>
              <a href={"/api/export/" + f} download>
                <Download /> {f.toUpperCase()}
              </a>
            </Button>
          ))}
        </div>
      </section>
      {admin && (
        <section className="panel stack">
          <h2>Restore a backup or update title details</h2>
          <p>
            Choose a trusted JSON backup, then decide whether to restore, merge or replace your library.
            With newer backups, you can also update just the book details. This keeps your progress, ratings and edits.
          </p>
          <input
            ref={file} disabled={locked || saving}
            aria-label="Backup file"
            type="file"
            accept=".json"
            onChange={async (e) => {
              set(null);
              const f = e.target.files?.[0];
              if (!f) return;
              try {
                const raw = await f.text();
                if (file.current?.files?.[0] !== f) return;
                const b = JSON.parse(raw);
                if (
                  ![1, 2, 3, 4, 5].includes(b.version) ||
                  (b.version===5 && !Array.isArray(b.sessions)) ||
                  ![b.entries, b.history, b.chapters].every(Array.isArray)
                )
                  throw Error();
                set(b);
              } catch {
                if (file.current?.files?.[0] !== f) return;
                clear(); notify("Choose a valid JSON backup from your library.");
              }
            }}
          />
          {backup && (
            <>
              <div className="row between wrap">
              <p>
                {backup.entries.length} titles · {backup.chapters.length}{" "}
                chapter records · {backup.history.length} changes
              </p>
              <Button variant="outline" disabled={locked || saving} onClick={clear}>Cancel</Button>
              </div>
              {backup.version >= 3 && (
                <Button
                  disabled={locked || saving}
                  onClick={async () => {
                    const result = await save("enrich", backup, "POST", "");
                    if (typeof result === "number")
                      notify(
                        "Updated details for " + result + " matching titles.",
                      );
                  }}
                >
                  Update title details only
                </Button>
              )}
            </>
          )}
          <Recovery backup={backup} clear={clear} lock={lock} saving={saving} />
        </section>
      )}
      <Link to="/imports">Import Center →</Link>
    </div>
  );
}
