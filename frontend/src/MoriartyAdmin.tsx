import {Registry} from "./Registry";
import { useState } from "react";
import { CaseFiles } from "./CaseFiles";
import { save, useData } from "./api";
import { MoriartyPower, useMoriarty } from "./Moriarty";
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
  const mine=useMoriarty();
  const { data, error, refetch } = useData<Status>("admin/moriarty");
  if (!data) return <p>{error?.message || "Checking configuration…"}</p>;
  return (
    <div className="stack intelligenceAdmin">
      <section className="panel stack">
        <div className="row between wrap">
          <h2 className="row">
            Moriarty controls
          </h2>
          <button onClick={() => refetch()}>Refresh status</button>
        </div>
        <p>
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
      <Registry/>
      <section className="panel stack">
        <h3>Daily allowances</h3>
        <small>
          Leave blank for the default. Zero blocks external AI.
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
                max={1000000}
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
      <CaseFiles active={!!mine && data.controls.enabled && data.controls.review} />
    </div>
  );
}
function ControlsPanel({ initial }: { initial: Controls }) {
  const [c, set] = useState(initial);
  const dirty=JSON.stringify(c)!==JSON.stringify(initial);
  return (
    <>
        <MoriartyPower global enabled={initial.enabled} change={()=>{
          const enabled=!initial.enabled;
          if(dirty && !confirm("Discard unsaved control changes?"))return;
          if(confirm(enabled?"Enable Moriarty for everyone? Readers can opt out.":"Turn off Moriarty for everyone? Saved changes will remain."))
            void save("admin/moriarty",{...initial,enabled},"PUT");
        }}/>
    <form
      className="stack"
      onSubmit={(e) => {
        e.preventDefault();
        void save("admin/moriarty", c, "PUT");
      }}
    >
      {(
        [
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
              max={k === "reviewReserve" ? c.dailyCap : 1000000}
              required
              value={c[k]}
              onChange={(e) => set({ ...c, [k]: Number(e.target.value) })}
            />
          </label>
        ))}
      </div>
      <button className="casePill">Save controls</button>
    </form>
    </>
  );
}
