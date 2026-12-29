import { useState } from "react";
import { Link } from "react-router-dom";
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
  revision: number;
};
type Status = {
  controls: Controls;
  health: {
    active: number;
    models: { name: string; model: string; ready: boolean; retryAt?: string }[];
  };
  readers: { id: number; label: string; cap?: number }[];
  usage: { actor: number; provider: string; task: string; attempts: number }[];
  issues: { title: string; edition_uid: string; issue: string }[];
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
          </form>
        ))}
        {data.usage.map((u) => (
          <small key={u.actor + u.provider + u.task}>
            #{u.actor} · {u.provider} · {u.task} · {u.attempts} attempts
          </small>
        ))}
      </section>
      <section className="panel stack">
        <h3>Catalogue review</h3>
        <p>
          Recent records with missing metadata or source errors. Check the
          edition before making changes.
        </p>
        <Link to="/admin?tab=sources">Open Source Manager →</Link>
        {!data.issues.length && (
          <small>
            {data.controls.review && data.controls.enabled
              ? "No issues returned."
              : "Review paused."}
          </small>
        )}
        {data.issues.map((i) => (
          <div key={i.edition_uid}>
            <strong>{i.title}</strong> · {i.issue}
            <small>{i.edition_uid}</small>
          </div>
        ))}
      </section>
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
        {(["readerCap", "dailyCap"] as const).map((k, i) => (
          <label key={k}>
            {i ? "Global daily attempts" : "Default per reader"}
            <input
              type="number"
              min={0}
              max={100}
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
