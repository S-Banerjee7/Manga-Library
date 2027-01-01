import { useEffect, useRef, useState } from "react";
import { create } from "zustand";
import {
  Bookmark,
  Heart,
  CircleCheck,
  Compass,
  CalendarPlus,
  Pause,
  OctagonX,
  Repeat2,
  BookOpen,
  X,
} from "lucide-react";
import { client, request, notify, hasStarted, statusBlocked, type Entry, type Page } from "./api";
import type { CardData } from "./feeds";
import "./reading.css";

const options = ["Plan to Read", "On Hold", "Dropped", "Rereading"] as const;
const symbols: Record<string, typeof Bookmark> = {
  "Plan to Read": CalendarPlus,
  "On Hold": Pause,
  Dropped: OctagonX,
  Rereading: Repeat2,
  Completed: CircleCheck,
  Reading: BookOpen,
};
type Change = Partial<Pick<Entry, "bookmark" | "favorite" | "status">>;
type Queue = {
  entry?: Entry;
  comic?: number;
  changes: Change[];
  overlay: Change;
};
const pending = create<Record<string, Queue | undefined>>(() => ({}));
const keyOf = (e?: Entry, comic?: number) =>
  e ? "entry:" + e.id : "comic:" + comic;
export function useReading(e: Entry) {
  const overlay = pending((s) => s[keyOf(e)]?.overlay);
  return overlay ? { ...e, ...overlay } : e;
}
export const usePending = (e: Entry) => pending((s) => !!s[keyOf(e)]);
export function confirmDrop(e: Entry) {
  return window.confirm(
    "Drop “" +
      e.title +
      "”?\n\nYour place stays saved. This records Dropped in reading history, pauses alerts and locks chapter changes until you change the status.",
  );
}

// Display every tap immediately. Only confirmed server revisions may drive the next write.
function enqueue(
  entry: Entry | undefined,
  comic: number | undefined,
  change: Change,
) {
  const key = keyOf(entry, comic);
  const current = pending.getState()[key];
  const queue: Queue = current ?? { entry, comic, changes: [], overlay: {} };
  queue.changes.push(change);
  queue.overlay = { ...queue.overlay, ...change };
  pending.setState({ [key]: queue });
  if (!current) void flush(key, queue);
}
function refresh(queue: Queue, failed = false) {
  const e = queue.entry,
    patch = queue.overlay;
  const relevant = (url: string) =>
    url === "library/" + e?.id ||
    url.startsWith("library?") ||
    /^discover\/(cards|saved|feed|trending)\?/.test(url);
  for (const query of client.getQueryCache().getAll()) {
    const url = String(query.queryKey[0]);
    if (!relevant(url)) continue;
    if (!query.state.data) {
      // An initial fetch might have started before this mutation committed.
      if (query.state.fetchStatus === "fetching")
        void query.promise?.then(
          () =>
            client.invalidateQueries({ queryKey: query.queryKey, exact: true }),
          () => {},
        );
      continue;
    }
    if (failed) {
      void client.invalidateQueries({ queryKey: query.queryKey, exact: true });
      continue;
    }
    // Prevent a slower, pre-write poll from replacing the committed response.
    if (query.state.fetchStatus === "fetching")
      void client.cancelQueries({ queryKey: query.queryKey, exact: true });
    const data = query.state.data;
    const replace = (row: Entry) =>
      e && row.id === e.id && row.revision <= e.revision ? e : row;
    const card = (c: CardData) => {
      if (e ? c.entry?.id !== e.id : c.comic?.id !== queue.comic) return c;
      return e
        ? {
            ...c,
            entry: replace(c.entry!),
            favorite: e.favorite,
            bookmark: e.bookmark,
          }
        : { ...c, ...patch };
    };
    if (url === "library/" + e?.id)
      client.setQueryData(query.queryKey, replace(data as Entry));
    else if (url.startsWith("library?") && e) {
      const page = data as Page;
      if (page.rows.some((row) => row.id === e.id))
        client.setQueryData(query.queryKey, {
          ...page,
          rows: page.rows.map(replace),
        });
    } else if (Array.isArray(data))
      client.setQueryData(query.queryKey, data.map(card));
    else if (
      typeof data === "object" &&
      "cards" in data &&
      Array.isArray(data.cards)
    )
      client.setQueryData(query.queryKey, {
        ...data,
        cards: data.cards.map(card),
      });
  }
  void client.invalidateQueries({
    predicate: (q) => {
      const url = String(q.queryKey[0]);
      if (url.startsWith("discover/saved?")) return true;
      if (!e) return false;
      if (url.startsWith("library?"))
        return !!patch.status || patch.favorite !== undefined;
      if (
        patch.status &&
        /^(history|analytics|inbox|notices|insights|updates)/.test(url)
      )
        return true;
      return /^(inbox|recommendations)/.test(url);
    },
  });
}
async function flush(key: string, queue: Queue) {
  let failed = false;
  try {
    while (queue.changes.length) {
      const change = queue.changes.shift()!;
      if (queue.entry) {
        queue.entry = await request<Entry>(
          "library/" + queue.entry.id + "/quick",
          "PUT",
          {
            ...change,
            revision: queue.entry.revision,
            confirmed: change.status === "Dropped",
          },
        );
      } else {
        const [kind, value] = Object.entries(change)[0];
        await request("discover/" + queue.comic + "/mark", "PUT", {
          kind,
          value,
        });
      }
      if (pending.getState()[key] !== queue) return;
    }
  } catch (err) {
    failed = true;
    if (pending.getState()[key] === queue) notify((err as Error).message);
  } finally {
    if (pending.getState()[key] === queue) {
      refresh(queue, failed);
      pending.setState({ [key]: undefined });
    }
  }
}
// Never run queued changes under a subsequent session.
client.getQueryCache().subscribe((event) => {
  if (event.type === "removed" && !client.getQueryCache().getAll().length)
    pending.setState({}, true);
});

export function StatusTag({ e }: { e: Entry }) {
  const { status } = useReading(e);
  const Icon = symbols[status];
  if (!Icon) return null;
  return (
    <span
      className="readerTag"
      data-reading={status}
      title={"Reading status · " + status}
    >
      <Icon aria-hidden size={14} />
      {status}
    </span>
  );
}

export function ReadingActions({
  entry,
  card,
}: {
  entry?: Entry;
  card?: CardData;
}) {
  const e = entry ?? card?.entry,
    comic = card?.comic.id;
  const state = pending((s) => s[keyOf(e, comic)]?.overlay);
  const mark = { ...card, ...e, ...state };
  const title = e?.title ?? card?.comic.title;
  const status = mark.status ?? "";
  const done = status === "Completed";
  const active = options.some((x) => x === status);
  const Status = active ? symbols[status] : Compass;
  const dialog = useRef<HTMLDialogElement>(null);
  const [open, show] = useState(false);
  useEffect(() => {
    if (open) dialog.current?.showModal();
  }, [open]);
  const change = (patch: Change) => enqueue(e, comic, patch);
  function choose(next: string) {
    if (!e) return;
    if (next === status && next === "Reading") return dialog.current?.close();
    if (next === status) next = "Reading";
    if (next === "Dropped" && !confirmDrop(e)) return;
    dialog.current?.close();
    change({ status: next });
  }
  return (
    <div
      className="readingActions"
      data-library={!!e}
      role="group"
      aria-label={"Actions · " + title}
    >
      {(["bookmark", "favorite"] as const).map((kind) => {
        const Icon = kind === "bookmark" ? Bookmark : Heart;
        const label = mark[kind]
          ? "Remove " + kind
          : kind === "bookmark"
            ? "Bookmark"
            : "Favorite";
        return (
          <button
            key={kind}
            type="button"
            className={"mark " + kind}
            title={label}
            aria-label={label + " · " + title}
            aria-pressed={!!mark[kind]}
            onClick={() => change({ [kind]: !mark[kind] })}
          >
            <Icon aria-hidden fill={mark[kind] ? "currentColor" : "none"} />
          </button>
        );
      })}
      {e && (
        <>
          <button
            type="button"
            className="finishTitle"
            data-reading="Completed"
            aria-pressed={done}
            title={done ? "Resume reading" : "Mark completed"}
            aria-label={
              (done ? "Resume reading" : "Mark completed") + " · " + title
            }
            onClick={() => choose(done ? "Reading" : "Completed")}
          >
            <CircleCheck aria-hidden />
          </button>
          <button
            type="button"
            title="Change status"
            aria-label={"Change status · " + title}
            aria-haspopup="dialog"
            aria-expanded={open}
            data-reading={active ? status : ""}
            aria-pressed={active}
            onClick={() => show(true)}
          >
            <Status aria-hidden />
          </button>
          {open && (
            <dialog
              className="readingDial"
              aria-label={"Reading status for " + title}
              ref={dialog}
              onClose={() => show(false)}
              onClick={(ev) => {
                if (ev.target === ev.currentTarget) dialog.current?.close();
              }}
            >
              <div>
                <div className="dialHeading">
                  <strong>Reading status</strong>
                  <button
                    type="button"
                    aria-label="Close status"
                    onClick={() => dialog.current?.close()}
                  >
                    <X />
                  </button>
                </div>
                <p>{title}</p>
                {e && !hasStarted(e) && <small>Save progress to pause, drop or reread.</small>}
                {e && statusBlocked(e,"Plan to Read") && <small>Plan to Read requires progress below chapter 1.</small>}
                <div className="dialOptions">
                  {options.map((name) => {
                    const Icon = symbols[name];
                    return (
                      <button
                        key={name}
                        type="button"
                        data-reading={name}
                        disabled={!!e && statusBlocked(e, name)}
                        aria-pressed={status === name}
                        onClick={() => choose(name)}
                      >
                        <Icon aria-hidden />
                        {name}
                      </button>
                    );
                  })}
                  <button
                    type="button"
                    className="dialCenter"
                    data-reading="Reading"
                    title="Reading"
                    aria-label="Reading"
                    onClick={() => choose("Reading")}
                  >
                    <BookOpen aria-hidden />
                  </button>
                </div>
                <small>
                  {active
                    ? "Tap the selected status again to return to Reading."
                    : "Choose the open book for Reading."}
                </small>
              </div>
            </dialog>
          )}
        </>
      )}
    </div>
  );
}
