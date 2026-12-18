import { useRef, useState } from "react";
import { UploadCloud } from "lucide-react";
import {
  useReactTable,
  getCoreRowModel,
  getPaginationRowModel,
} from "@tanstack/react-table";
import { Button } from "./components/ui/button";
import { request, notify, save, useData } from "./api";
import { Link } from "react-router-dom";
export type Preview = {
  raw: string;
  title: string;
  chapter: string;
  review: boolean;
  duplicate: boolean;
  existing: string | null;
  decision: string;
};
type Job = {
  id: number;
  created: string;
  state: string;
  total: number;
  processed: number;
  applied: number;
  skipped: number;
  failed: number;
  preserved: number;
};
const policies = [
  ["keep", "Keep existing chapter"],
  ["higher", "Keep higher chapter"],
  ["replace", "Use imported chapter"],
  ["ask", "Ask for confirmation"],
  ["skip", "Skip duplicates"],
];
const cols = [{ accessorKey: "title" }, { accessorKey: "chapter" }];
export function ImportCenter() {
  const [text, input] = useState(""),
    [format, choose] = useState("txt"),
    [rows, set] = useState<Preview[]>([]),
    [policy, configure] = useState("keep"),
    [busy, wait] = useState(false),
    [flagged, filter] = useState(false);
  const file = useRef<HTMLInputElement>(null);
  const admin = useData<{ role: string }>("me").data?.role === "ADMIN";
  const { data: dump } = useData<{
    available: boolean;
    state: string;
    scanned: number;
    matched: number;
  }>("catalogue/dump", 5000, admin);
  const { data: jobs } = useData<Job[]>("imports", 2500);
  const needs = (r: Preview) =>
    r.decision !== "skip" &&
    (r.review ||
      !r.title.trim() ||
      (policy === "ask" && r.duplicate && r.decision === "auto"));
  const pending = rows.filter(needs).length;
  const table = useReactTable({
    columns: cols,
    data: rows,
    getCoreRowModel: getCoreRowModel(),
    getPaginationRowModel: getPaginationRowModel(),
    autoResetPageIndex: false,
    initialState: { pagination: { pageSize: 20, pageIndex: 0 } },
  });
  async function read(f?: File) {
    if (!f) return;
    const ext = f.name.split(".").pop()?.toLowerCase() || "";
    if (!["csv", "txt", "json"].includes(ext) || f.size > 5000000)
      return notify("Choose a TXT, CSV or JSON file up to 5 MB");
    try {
      input(
        new TextDecoder("utf-8", { fatal: true }).decode(await f.arrayBuffer()),
      );
      choose(ext);
      set([]);
    } catch {
      notify("Save the file as UTF-8 and try again.");
    }
  }
  const preview = async () => {
    wait(true);
    try {
      set(
        await request<Preview[]>("imports/preview", "POST", { text, format }),
      );
      table.setPageIndex(0);
      filter(false);
    } catch (e) {
      notify((e as Error).message);
    } finally {
      wait(false);
    }
  };
  const change = (i: number, patch: Partial<Preview>) =>
    set((old) => old.map((r, j) => (j === i ? { ...r, ...patch } : r)));
  const show = flagged
    ? table
        .getCoreRowModel()
        .rows.filter((r) => needs(r.original))
        .slice(0, 20)
    : table.getRowModel().rows;
  return (
    <div className="stack">
      {!rows.length ? (
        <section className="panel stack">
          <h2>Bring your reading list</h2>
          <p>
            One title per line, followed by your current chapter. CSV uses title
            and chapter as its first columns. JSON accepts an array of title and
            chapter objects.
          </p>
          <input
            ref={file}
            hidden
            type="file"
            accept=".txt,.csv,.json"
            onChange={(e) => {
              read(e.target.files?.[0]);
              e.target.value = "";
            }}
          />
          <button
            className="drop"
            onClick={() => file.current?.click()}
            onDragOver={(e) => e.preventDefault()}
            onDrop={(e) => {
              e.preventDefault();
              read(e.dataTransfer.files[0]);
            }}
          >
            <UploadCloud />
            Choose a file or drop it here<small>TXT, CSV or JSON · 5 MB</small>
          </button>
          <label>
            Paste your list
            <textarea
              rows={7}
              value={text}
              placeholder={"Solo leveling 121\n86 12\n20th Century Boys 100"}
              onChange={(e) => input(e.target.value)}
            />
          </label>
          <div className="row between wrap">
            <select
              aria-label="File type"
              value={format}
              onChange={(e) => choose(e.target.value)}
            >
              {["txt", "csv", "json"].map((v) => (
                <option key={v} value={v}>
                  {v.toUpperCase()}
                </option>
              ))}
            </select>
            <Button disabled={busy || !text.trim()} onClick={preview}>
              {busy ? "Parsing…" : "Preview import"}
            </Button>
          </div>
        </section>
      ) : (
        <section className="panel stack">
          <div className="row wrap between">
            <h2>Review {rows.length} entries</h2>
            <button onClick={() => set([])}>Edit input</button>
          </div>
          <p>
            {rows.filter((r) => r.duplicate).length} duplicates · {pending} need
            confirmation. A unique catalogue alias uses the existing library name. Check the original line above each title. Ambiguous editions need your review. Artwork and match review follow import. Ratings stay
            unchanged.
          </p>
          <div className="row wrap between">
            <label>
              Duplicate policy
              <select
                value={policy}
                onChange={(e) => configure(e.target.value)}
              >
                {policies.map(([k, v]) => (
                  <option key={k} value={k}>
                    {v}
                  </option>
                ))}
              </select>
            </label>
            <button onClick={() => filter(!flagged)}>
              {flagged ? "All rows" : "Show unresolved"}
            </button>
          </div>
          {show.map(({ index: i, original: r }) => (
            <div key={i} className="preview">
              <small>
                {i + 1} · {r.raw}
              </small>
              <div className="row wrap">
                <input
                  aria-label={"Title " + (i + 1)}
                  value={r.title}
                  onChange={(e) => change(i, { title: e.target.value })}
                />
                <input
                  aria-label={"Chapter " + (i + 1)}
                  value={r.chapter}
                  onChange={(e) => change(i, { chapter: e.target.value })}
                />
                <select
                  aria-label={"Action " + (i + 1)}
                  value={r.decision}
                  onChange={(e) => change(i, { decision: e.target.value })}
                >
                  <option value="auto">Use policy</option>
                  <option value="skip">Skip row</option>
                  <option value="keep">Keep existing</option>
                  <option value="replace">Use imported</option>
                </select>
                {r.duplicate && (
                  <span className="warning">
                    Duplicate · was {r.existing || "—"}
                  </span>
                )}
                {r.review && (
                  <button
                    className="warning"
                    onClick={() => change(i, { review: false })}
                  >
                    Confirm split
                  </button>
                )}
              </div>
            </div>
          ))}
          {!flagged && table.getPageCount() > 1 && (
            <div className="row">
              <button
                disabled={!table.getCanPreviousPage()}
                onClick={() => table.previousPage()}
              >
                Previous
              </button>
              {table.getState().pagination.pageIndex + 1} /{" "}
              {table.getPageCount()}
              <button
                disabled={!table.getCanNextPage()}
                onClick={() => table.nextPage()}
              >
                Next
              </button>
            </div>
          )}
          <Button
            disabled={!!pending || busy}
            onClick={async () => {
              wait(true);
              if (
                await save(
                  "imports",
                  { rows, policy },
                  "POST",
                  "Import started",
                )
              ) {
                set([]);
                input("");
              }
              wait(false);
            }}
          >
            Confirm import
          </Button>
        </section>
      )}
      {dump?.available && (
        <section className="panel stack">
          <h2>Local MangaBaka catalogue</h2>
          <p>
            {dump.state} · {dump.scanned} scanned · {dump.matched} matched. Run
            after your list finishes importing.
          </p>
          <Button
            disabled={dump.state === "scanning"}
            onClick={() =>
              save("catalogue/dump", {}, "POST", "Scanning local catalogue")
            }
          >
            Match from JSONL
          </Button>
        </section>
      )}
      <div className="row between">
        <h2>Import history</h2>
        <Link to="/review">Match review →</Link>
      </div>
      {!jobs?.length && <p>No jobs yet.</p>}
      {jobs?.map((j) => (
        <div className="panel stack small" key={j.id}>
          <div className="row between">
            <b>
              Import #{j.id} · {j.state}
            </b>
            <a
              download={"import-" + j.id + ".json"}
              href={"/api/imports/" + j.id}
            >
              Download log
            </a>
          </div>
          <progress value={j.processed} max={j.total} />
          <p>
            {j.applied} applied · {j.skipped} skipped · {j.failed} conflicts ·{" "}
            {j.total - j.processed} remaining · {j.preserved} protected
          </p>
          <div className="row wrap">
            {(j.state === "running"
              ? ["pause", "cancel"]
              : j.state === "paused"
                ? ["resume", "cancel"]
                : ["done", "cancelled"].includes(j.state)
                  ? [
                      ...(j.failed && j.state === "done" ? ["retry"] : []),
                      "rollback",
                    ]
                  : []
            ).map((action) => (
              <Button
                key={action}
                variant="outline"
                onClick={() => {
                  if (
                    !["rollback", "cancel"].includes(action) ||
                    confirm(
                      action === "rollback"
                        ? "Reverse unchanged entries from this import? Later edits are protected."
                        : "Stop processing remaining rows?",
                    )
                  )
                    save("imports/" + j.id + "/" + action, {});
                }}
              >
                {action}
              </Button>
            ))}
          </div>
        </div>
      ))}
    </div>
  );
}
