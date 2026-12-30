import { useState } from "react";
import { CaseFiles } from "./CaseFiles";
import { save, useData } from "./api";
import { Signature } from "./Moriarty";
type Controls = {
  enabled: boolean;
  guide: boolean;
  taste: boolean;
  review: boolean;
  groq: boolean;
  openrouter: boolean;
  preferGroq: boolean;
  readerCap: number;
  dailyCap: number;
  reviewReserve: number;
  revision: number;
};
type Status = {
  controls: Controls;
  health: {
    active: number;
    last?: Record<string, { outcome: string; latencyMs: number }>;
    reasoning?: { name:string;model:string;ready:boolean }[];
    models: { name: string; model: string; ready: boolean; retryAt?: string }[];
  };
  readers: { id: number; label: string; credited: number; cap?: number }[];
  usage: { actor: number; provider: string; task: string; attempts: number }[];
};
export function MoriartyAdmin() {
  const { data, error, refetch } = useData<Status>("admin/moriarty");
  if (!data) return <p>{error?.message || "Checking configuration…"}</p>;
  return (
    <div className="stack">
      <section className="panel stack">
        <div className="row between wrap">
          <h2 className="row">
            <Signature /> Moriarty
          </h2>
          <button onClick={() => refetch()}>Refresh status</button>
        </div>
        <p>
          {data.controls.enabled ? "Available" : "Paused"} ·{" "}
          {data.health.active} running ·{" "}
          {data.usage.reduce((n, r) => n + r.attempts, 0)} of{" "}
          {data.controls.dailyCap} attempts today (UTC)
        </p>
        <button
          disabled={!data.health.active}
          onClick={() => void save("admin/moriarty/cancel", {})}
        >
          Cancel active analysis
        </button>
        <ControlsPanel key={data.controls.revision} initial={data.controls} />
      </section>
      <section className="panel stack">
        <h3>Provider readiness</h3>
        {data.health.models.map((m) => (
          <p key={m.name}>
            {m.name} · {m.model || "No approved model"} ·{" "}
            {m.ready
              ? "Configured"
              : "Check credentials, model and review date"}{" "}
            <small>Complex tasks · {data.health.reasoning?.find(r=>r.name===m.name)?.model || "No reviewed model"}</small>
            {data.health.last?.[m.name] && (
              <small>
                Last attempt · {data.health.last[m.name].outcome} ·{" "}
                {data.health.last[m.name].latencyMs} ms
              </small>
            )}
            <small>
              {Math.max(
                0,
                20 -
                  data.usage
                    .filter((u) => u.provider === m.name)
                    .reduce((n, u) => n + u.attempts, 0),
              )}{" "}
              of 20 local provider attempts left
            </small>
            {m.retryAt && Date.parse(m.retryAt) > Date.now()
              ? "· Cooling down until " +
                new Date(m.retryAt).toLocaleTimeString()
              : ""}
          </p>
        ))}
        <small>
          Readiness checks local settings only. Both services require a
          free-only account, zero retention and reader consent. A failed attempt
          counts. No background inference runs.
        </small>
        <h3>Daily allowances</h3>
        <small>
          Leave blank for the default. Zero blocks external ranking.
          Administrators share the global and provider limits.
        </small>
        {data.readers.map((r) => (
          <form
            key={r.id + "-" + r.cap}
            className="row wrap"
            onSubmit={(e) => {
              e.preventDefault();
              const n = new FormData(e.currentTarget).get("cap");
              void save(
                "admin/moriarty/limit",
                { reader: r.id, cap: n ? Number(n) : null },
                "PUT",
              );
            }}
          >
            <label>
              {r.label} · #{r.id}
              <input
                type="number"
                min={0}
                max={100}
                name="cap"
                defaultValue={r.cap ?? ""}
                placeholder="Default"
              />
            </label>
            <button>Save limit</button>
            <button
              type="button"
              onClick={() => {
                if (
                  confirm(
                    "Reset this reader’s allowance? Provider and global totals stay unchanged.",
                  )
                )
                  void save("admin/moriarty/reset/" + r.id, {});
              }}
            >
              Reset allowance
            </button>
            <small>
              {Math.max(
                0,
                (r.cap ?? data.controls.readerCap) +
                  r.credited -
                  data.usage
                    .filter((u) => u.actor === r.id)
                    .reduce((sum, u) => sum + u.attempts, 0),
              )}{" "}
              personal attempts left
            </small>
          </form>
        ))}
        {data.usage.map((u) => (
          <small key={u.actor + u.provider + u.task}>
            #{u.actor} · {u.provider} · {u.task} · {u.attempts} attempts
          </small>
        ))}
      </section>
      <CaseFiles active={data.controls.enabled && data.controls.review} />
    </div>
  );
}
function ControlsPanel({ initial }: { initial: Controls }) {
  const [c, set] = useState(initial);
  return (
    <form
      className="stack"
      onSubmit={(e) => {
        e.preventDefault();
        if (
          initial.enabled === c.enabled ||
          confirm(
            c.enabled
              ? "Enable Moriarty for eligible readers?"
              : "Pause Moriarty? Already dispatched requests may finish. Saved changes remain.",
          )
        )
          void save("admin/moriarty", c, "PUT");
      }}
    >
      {(
        [
          "enabled",
          "guide",
          "taste",
          "review",
          "groq",
          "openrouter",
          "preferGroq",
        ] as const
      ).map((k, i) => (
        <label className="row" key={k}>
          <input
            type="checkbox"
            checked={c[k]}
            onChange={(e) => set({ ...c, [k]: e.target.checked })}
          />
          {
            [
              "Enable Moriarty",
              "Guide and search",
              "Taste Analysis",
              "Match and catalogue review",
              "Allow Groq",
              "Allow OpenRouter",
              "Prefer Groq when both qualify",
            ][i]
          }
        </label>
      ))}
      <div className="row wrap">
        {(["readerCap", "dailyCap", "reviewReserve"] as const).map((k, i) => (
          <label key={k}>
            {i === 2
              ? "Reserve for review"
              : i
                ? "Global daily attempts"
                : "Default per reader"}
            <input
              type="number"
              min={0}
              max={k === "reviewReserve" ? c.dailyCap : 100}
              required
              value={c[k]}
              onChange={(e) => set({ ...c, [k]: Number(e.target.value) })}
            />
          </label>
        ))}
      </div>
      <button className="casePill">Save controls</button>
    </form>
  );
}
