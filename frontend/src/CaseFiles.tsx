import { Explain } from "./Moriarty";
import { useState } from "react";
import { Link } from "react-router-dom";
import { request, save, useData } from "./api";

const base = "admin/moriarty/cases";
type Proposal = {
  token: string;
  field: string;
  reason: string;
  before?: string;
  after: string;
};
type Issue = {
  id:number;
  edition_uid: string;
  title: string;
  issue: string;
  dismiss: string;
  spacing?: Proposal;
  format?: string;
  total?: number;
  publication?: string;
};
type Evidence = {
  choices: Proposal[];
  related: { id:number; title:string; format?:string; authors?:string; publication?:string; total?:number; reason:string }[];
  conflicts: string[];
  sources: {
    source_key: string;
    state: string;
    problem?: string;
    latest?: string;
  }[];
  origins: { provider: string; remote_key: string }[];
};
type Change = {
  id: number;
  batch: string;
  actor: number;
  edition: string;
  title?: string;
  approved: string;
  undone?: string;
  field_name: string;
  evidence: string;
  previous_value?: string;
  approved_value: string;
};

function Diff({ before, after }: { before?: string; after: string }) {
  return (
    <small style={{ whiteSpace: "pre-wrap", overflowWrap: "anywhere" }}>
      {before || "Empty"} → {after}
    </small>
  );
}
export function CaseFiles({ active }: { active: boolean }) {
  const [page, go] = useState(0);
  const { data, error } = useData<Issue[]>(
    base + "?page=" + page,
    undefined,
    active,
  );
  const [chosen, select] = useState<Record<string, Proposal[]>>({});
  const [proof, set] = useState<Record<string, Evidence>>({});
  const [message, tell] = useState("");
  const [busy, wait] = useState(false);
  const selected = Object.values(chosen).flat();
  function reset() {
    select({});
    set({});
    tell("");
  }
  async function inspect(uid: string, refresh: boolean) {
    wait(true);
    tell("");
    try {
      const response = await request<Evidence>(
        base + "/" + uid + "/inspect?refresh=" + refresh,
        "POST",
        {},
      );
      set((prev) => ({ ...prev, [uid]: response }));
      select((prev) => ({ ...prev, [uid]: [] }));
    } catch (e) {
      tell((e as Error).message);
    } finally {
      wait(false);
    }
  }
  return (
    <section className="panel stack">
      <h3>Case Files</h3>
      <p>
        Compare shared editions. A correction stays in place across automatic
        refreshes. Dismiss a finding to hide this version of the evidence.
      </p>
      <Link to="/admin?tab=sources">Open Source Manager →</Link>
      {active ? (
        <>
          <div className="row wrap">
            <button
              disabled={!page || busy}
              onClick={() => {
                reset();
                go(page - 1);
              }}
            >
              Previous
            </button>{" "}
            Page {page + 1}
            <button
              disabled={data?.length !== 24 || busy}
              onClick={() => {
                reset();
                go(page + 1);
              }}
            >
              Next
            </button>
            <button
              disabled={!data?.some((r) => r.spacing) || busy}
              onClick={() =>
                select(
                  Object.fromEntries(
                    (data || []).map((r) => [
                      r.edition_uid,
                      r.spacing ? [r.spacing] : [],
                    ]),
                  ),
                )
              }
            >
              Select spacing fixes
            </button>
          </div>
          {error && <p role="alert">{error.message}</p>}
          {!data?.length && !error && (
            <small>
              {data ? "No more open findings." : "Checking editions…"}
            </small>
          )}
          {data?.map((row) => {
            const uid = row.edition_uid,
              details = proof[uid],
              list = chosen[uid] || [];
            const proposals: Proposal[] = [
              ...(row.spacing ? [row.spacing] : []),
              ...(details?.choices || []),
              {
                token: row.dismiss,
                field: "dismiss",
                reason: "Dismiss this finding",
                after: "",
              },
            ];
            return (
              <details key={uid} className="caseEvidence">
                <summary>
                  {list.length ? "✓ " : ""}
                  {row.title} · {row.issue}
                </summary>
                <div className="stack small">
                  <small>
                    {[
                      row.format,
                      row.publication,
                      row.total && row.total + " chapters",
                      uid,
                    ]
                      .filter(Boolean)
                      .join(" · ")}
                  </small>
                  <div className="row wrap">
                    <Explain focus="catalogue" subject={row.id}/>
                    <button disabled={busy} onClick={() => inspect(uid, false)}>
                      Check saved evidence
                    </button>
                    <button disabled={busy} onClick={() => inspect(uid, true)}>
                      Compare with provider
                    </button>
                  </div>
                  {details && <>
                    <Link to={"/admin?tab=sources&edition="+encodeURIComponent(uid)+"&format="+encodeURIComponent(row.format||"")}>Set up a source for this edition →</Link>
                    {details.conflicts.length>0 && <small>Conflicting chapter destinations · {details.conflicts.join(", ")}. Check the source before linking.</small>}
                    {details.related.length>0 && <div className="stack small">
                      <strong>Compare editions</strong>
                      <small>{row.title} · {[row.format,row.publication,row.total].filter(Boolean).join(" · ")}</small>
                      {details.related.map(other=><div key={other.id}>
                        <strong>{other.title}</strong> · {other.reason}
                        <div>{[other.format,other.authors,other.publication,other.total&&other.total+" chapters"].filter(Boolean).join(" · ")}</div>
                      </div>)}
                      <details><summary>Compare saved covers</summary>
                        <div className="row wrap">{[row,...details.related].map(item=>
                          <figure key={item.id} style={{margin:0,maxWidth:120}}>
                            <img width="96" height="134" style={{objectFit:"contain"}} loading="lazy" alt={item.title}
                              src={"/api/covers/"+item.id} onError={e=>{e.currentTarget.hidden=true}}/>
                            <figcaption>{item.format} · #{item.id}</figcaption>
                          </figure>)}</div>
                      </details>
                    </div>}
                  </>}
                  {details?.origins.map((o) => (
                    <small key={o.provider}>
                      {o.provider} · {o.remote_key}
                    </small>
                  ))}
                  {details?.sources.map((s) => (
                    <small key={s.source_key}>
                      {s.source_key} · {s.state} ·{" "}
                      {s.problem ||
                        (s.latest ? "Latest " + s.latest : "No listed label")}
                    </small>
                  ))}
                  {details && !details.choices.length && (
                    <small>No alternative values found.</small>
                  )}
                  {proposals.map((p) => (
                    <label key={p.token}>
                      <input
                        type="checkbox"
                        checked={list.some((c) => c.token === p.token)}
                        onChange={(e) => {
                          const keep = list.filter(
                            (c) =>
                              p.field !== "dismiss" &&
                              c.field !== "dismiss" &&
                              c.field !== p.field,
                          );
                          select({
                            ...chosen,
                            [uid]: e.target.checked ? [...keep, p] : keep,
                          });
                        }}
                      />{" "}
                      {p.reason}
                      {p.field !== "dismiss" && (
                        <>
                          {" "}
                          · {p.field}
                          <Diff before={p.before} after={p.after} />
                        </>
                      )}
                    </label>
                  ))}
                </div>
              </details>
            );
          })}
          {message && <p role="alert">{message}</p>}
          {!!selected.length && (
            <div className="stack small">
              <strong>Review {selected.length} shared changes</strong>
              {data?.map((row) =>
                chosen[row.edition_uid]?.map((p) => (
                  <div key={p.token}>
                    {row.title} · {p.field}
                    {p.field !== "dismiss" && (
                      <Diff before={p.before} after={p.after} />
                    )}
                  </div>
                )),
              )}
              <div className="row wrap">
                <button onClick={reset}>Clear</button>
                <button
                  disabled={busy || selected.length > 24}
                  onClick={async () => {
                    if (
                      confirm("Approve these changes for all readers?") &&
                      (await save(base, {
                        tokens: selected.map((p) => p.token),
                      }))
                    )
                      reset();
                  }}
                >
                  Approve selected (up to 24)
                </button>
              </div>
            </div>
          )}
        </>
      ) : (
        <small>Review paused. History remains available.</small>
      )}
      <CaseHistory onChange={reset} />
    </section>
  );
}
function CaseHistory({ onChange }: { onChange: () => void }) {
  const [before, page] = useState(0),
    [selected, pick] = useState<number[]>([]);
  const { data, error } = useData<Change[]>(base + "/history?before=" + before);
  return (
    <details>
      <summary>Shared action history</summary>
      <div className="stack small">
        {error && <p>{error.message}</p>}
        {data?.map((a) => (
          <div key={a.id}>
            <label>
              <input
                type="checkbox"
                disabled={!!a.undone}
                checked={selected.includes(a.id)}
                onChange={(e) =>
                  pick(
                    e.target.checked
                      ? [...selected, a.id]
                      : selected.filter((i) => i !== a.id),
                  )
                }
              />{" "}
              {a.title || a.edition} · {a.field_name}{" "}
              {a.undone ? "· Reversed" : ""}
            </label>
            <small>
              {a.evidence} · #{a.actor} · {a.approved} · Batch{" "}
              {a.batch.slice(0, 8)}
            </small>
            {a.field_name !== "dismiss" && (
              <Diff before={a.previous_value} after={a.approved_value} />
            )}
            {!a.undone && (
              <button
                onClick={() =>
                  pick(
                    data
                      .filter((b) => !b.undone && b.batch === a.batch)
                      .map((b) => b.id),
                  )
                }
              >
                Select batch on page
              </button>
            )}
          </div>
        ))}
        <div className="row wrap">
          <button
            disabled={!selected.length || selected.length > 24}
            onClick={async () => {
              if (
                confirm(
                  "Reverse these shared changes? A conflict stops the whole selection.",
                ) &&
                (await save(base + "/undo", { ids: selected }))
              ) {
                pick([]);
                onChange();
              }
            }}
          >
            Undo selected ({selected.length}/24)
          </button>
          {!!before && (
            <button
              onClick={() => {
                page(0);
                pick([]);
              }}
            >
              Newest
            </button>
          )}
          {data?.length === 48 && (
            <button
              onClick={() => {
                page(data[47].id);
                pick([]);
              }}
            >
              Older
            </button>
          )}
          <button
            onClick={() => {
              if (
                confirm(
                  "Permanently remove up to 500 reversed records older than 30 days?",
                )
              )
                void save(base + "/history", undefined, "DELETE");
            }}
          >
            Clear old reversals
          </button>
        </div>
      </div>
    </details>
  );
}
