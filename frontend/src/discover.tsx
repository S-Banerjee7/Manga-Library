import { Recovery } from "./Recovery";
import { decide } from "./review";
import { DiscoveryTile, type CardData } from "./feeds";
import { useState, useRef } from "react";
import { Link } from "react-router-dom";
import { Plus, ThumbsUp, ThumbsDown, EyeOff, Download } from "lucide-react";
import { type Entry, type Comic, useData, useUI, save, update, notify } from "./api";
import { Button } from "./components/ui/button";
import { Cover, Empty } from "./library";
type Search = { online: boolean; hits: { comic: Comic; confidence: number }[] };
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
  const { data, isError } = useData<Search | Comic[]>(
    picks ? "recommendations" : "explore?q=" + encodeURIComponent(q),
  );
  const hits = (
    Array.isArray(data)
      ? data.map((comic) => ({ comic, confidence: 0 }))
      : data?.hits || []
  ).filter((x) => !format || x.comic.format === format);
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
              aria-label="Catalogue query"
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
          ? "Local similarity scores use your ratings, favorites, genres, tags, authors and format. They are not probabilities."
          : data && !Array.isArray(data) && !data.online
            ? "Offline · Showing cached titles."
            : q
              ? "MangaBaka · Title similarity is a guide. Check the format and authors."
              : "Popular on MangaBaka"}
      </p>
      {isError ? (
        <Empty>Could not load the catalogue.</Empty>
      ) : !data ? (
        <div className="skeleton" />
      ) : !hits.length ? (
        <Empty>
          No candidates found. Try another name or select All formats.
        </Empty>
      ) : (
        <div className={target ? "matchResults" : "gridbooks"}>
          {hits.map(({ comic: c, confidence }) => {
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
                      {c.format} {confidence ? " · " + confidence + "/100" : ""}
                      {picks ? " · " + c.score + "/100" : ""}
                    </p>
                    <p>{c.reason || c.authors || c.genres}</p>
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
                    reason={picks ? c.reason : undefined}
                  />
                ) : (
                  <div className="skeleton" />
                )}
                {picks && (
                  <div className="row between">
                    {(
                      [
                        ["like", ThumbsUp],
                        ["dislike", ThumbsDown],
                        ["hide", EyeOff],
                      ] as const
                    ).map(([name, Icon]) => (
                      <button
                        key={name}
                        title={name}
                        onClick={() =>
                          save("feedback/" + c.id + "?reaction=" + name, {})
                        }
                      >
                        <Icon />
                      </button>
                    ))}
                  </div>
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
      <section className="panel stack">
        <h2>Export your library</h2>
        <p>
          JSON includes bookmarks, favorites, personal ratings, notes,
          collections, genres, tags, metadata IDs, chapter records and progress
          history. CSV is for spreadsheets. TXT recreates your simple title and
          chapter list.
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
          <h2>Restore or apply metadata</h2>
          <p>
            Use a trusted MangaVault export. Choose Restore, Merge or Replace after selecting a file.
            Apply metadata fills matching titles from a v3 or newer file and
            keeps your reading progress, ratings and custom edits.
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
                  ![1, 2, 3, 4].includes(b.version) ||
                  ![b.entries, b.history, b.chapters].every(Array.isArray)
                )
                  throw Error();
                set(b);
              } catch {
                if (file.current?.files?.[0] !== f) return;
                clear(); notify("Invalid backup file");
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
                        "Applied metadata to " + result + " matching titles.",
                      );
                  }}
                >
                  Apply metadata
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
