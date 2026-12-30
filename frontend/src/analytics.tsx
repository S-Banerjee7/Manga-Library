import {AskButton} from "./Moriarty";
import { LifetimeActivity } from "./ReadingPass";
import { useState } from "react";
import { Link } from "react-router-dom";
import {
  AreaChart,
  Area,
  XAxis,
  YAxis,
  Tooltip,
  ResponsiveContainer,
  CartesianGrid,
} from "recharts";
import {
  Activity,
  CalendarDays,
  Flame,
  TrendingUp,
  Layers,
} from "lucide-react";
import { type Stats, useData } from "./api";
import { publications } from "./releases";

type Count = { name: string; value: number };
type Metrics = {
  started: number;
  matched: number;
  rated: number;
  favorites: number;
  updates: number;
  titles: number;
  activeDays: number;
  best: number;
  streak:number;
  zone:string;
  gain: number;
  step: number;
  trend: Count[];
  gaps: Count[];
  genres: Count[];
  tags: Count[];
  formats: Count[];
  publications: Count[];
  leaders: (Count & { id: number })[];
};
const stamp = (s: string) =>
  new Date(s + "T12:00").toLocaleDateString(undefined, {
    month: "short",
    day: "numeric",
  });
function Breakdown({
  name,
  rows,
  filter,
  tone = "violet",
  empty = "No data yet",
}: {
  name: string;
  rows: Count[];
  filter?: string;
  tone?: string;
  empty?: string;
}) {
  const max = Math.max(...rows.map((r) => r.value), 1);
  return (
    <section className={"panel stack breakdown " + tone}>
      <h2>{name}</h2>
      {!rows.length ? (
        <p>{empty}</p>
      ) : (
        rows.map((r) => {
          const title =
            filter === "publication" ? publications[r.name] || r.name : r.name;
          const content = (
            <>
              <span>{title}</span>
              <strong>{r.value}</strong>
              <i>
                <b style={{ width: (r.value / max) * 100 + "%" }} />
              </i>
            </>
          );
          return filter ? (
            <Link
              className="metricBar"
              key={r.name}
              to={"/library?" + filter + "=" + encodeURIComponent(r.name)}
            >
              {content}
            </Link>
          ) : (
            <div className="metricBar" key={r.name}>
              {content}
            </div>
          );
        })
      )}
    </section>
  );
}
export default function Analytics() {
  const [days, set] = useState(30);
  const stats = useData<Stats>("analytics"),
    result = useData<Metrics>(
      "insights?days=" +
        days,
    );
  const s = stats.data,
    m = result.data;
  if (result.isError || stats.isError)
    return (
      <button
        onClick={() => {
          result.refetch();
          stats.refetch();
        }}
      >
        Retry analytics
      </button>
    );
  if (!s || !m) return <div className="skeleton" />;
  const proportion = (n: number) => Math.round((100 * n) / (s.total || 1));
  return (
    <div className="stack insights">
      <div><AskButton personal label="Explain my reading stats" initial="My stats"/></div>
      <LifetimeActivity/>
      <section className="panel stack overview">
        <div className="row wrap between">
          <h2 className="row">
            <Layers />
            Library overview
          </h2>
          <Link to="/library">{s.total} titles →</Link>
        </div>
        <div className="metricCards">
          {[
            ["With progress", m.started,"started=true"],
            ["Reading", s.reading,"status=Reading"],
            ["Completed", s.completed,"status=Completed"],
            ["Favorites", m.favorites,"favorite=true"],
          ].map(([label, n, query]) => (
            <Link key={label} to={"/library?"+query}>
              <small>{label}</small>
              <strong>{n}</strong>
            </Link>
          ))}
        </div>
        <div className="coverage">
          <i style={{ width: proportion(m.matched) + "%" }} />
        </div>
        <div className="row wrap between">
          <small>
            {proportion(m.matched)}% confirmed · {m.matched} of {s.total}{" "}
            matches
          </small>
          <Link to="/review">Review matches →</Link>
        </div>
      </section>
      <section className="panel stack trend">
        <div className="row between wrap">
          <h2 className="row">
            <Activity />
            Reading activity
          </h2>
          <select
            aria-label="Activity period"
            value={days}
            onChange={(ev) => set(+ev.target.value)}
          >
            {[7, 30, 90, 365].map((d) => (
              <option key={d} value={d}>
                Last {d} days
              </option>
            ))}
          </select>
        </div>
        <div className="metricCards">
          {[
            [CalendarDays, "Active days", m.activeDays],
            [Flame, "Best streak", m.best + "d"],
            [TrendingUp, "Forward progress", "+" + m.gain],
            [Layers, "Titles updated", m.titles],
          ].map(([Icon, label, n]: any) => (
            <div key={label}>
              <small>
                <Icon />
                {label}
              </small>
              <strong>{n}</strong>
            </div>
          ))}
        </div>
        <small>Through today · {m.zone?.replaceAll("_"," ")} · {m.streak} consecutive {m.streak===1?"day":"days"} in this period
          {m.activeDays>0&&<> · {(m.gain/m.activeDays).toLocaleString(undefined,{maximumFractionDigits:2})} chapters of forward progress per active day</>}
        </small>
        <small>Forward progress adds increases between known chapter numbers. A correction or reread can cover the same chapter twice. Undo removes the original update.</small>
        {m.updates ? (
          <>
            <small>
              {m.updates} progress {m.updates === 1 ? "update" : "updates"} ·{" "}
              {m.step === 1 ? "Daily" : m.step + "-day groups"}
            </small>
            <div className="plotFrame">
              <ResponsiveContainer width="100%" height={195}>
                <AreaChart
                  data={m.trend}
                  margin={{ top: 8, right: 14, bottom: 0, left: -22 }}
                >
                  <defs>
                    <linearGradient id="activity" x1="0" y1="0" x2="0" y2="1">
                      <stop
                        offset="0%"
                        stopColor="var(--tintMid,#a273ff)"
                        stopOpacity={0.55}
                      />
                      <stop offset="100%" stopColor="var(--tintMid,#a273ff)" stopOpacity={0} />
                    </linearGradient>
                  </defs>
                  <CartesianGrid
                    vertical={false}
                    stroke="var(--border)"
                    strokeDasharray="4 4"
                  />
                  <XAxis
                    dataKey="name"
                    tickFormatter={stamp}
                    tick={{ fontSize: 11, fill: "var(--sub)" }}
                    minTickGap={24}
                    axisLine={false}
                    tickLine={false}
                  />
                  <YAxis
                    allowDecimals={false}
                    tick={{ fontSize: 11, fill: "var(--sub)" }}
                    axisLine={false}
                    tickLine={false}
                  />
                  <Tooltip
                    labelFormatter={(v) => stamp(String(v))}
                    contentStyle={{
                      background: "var(--card)",
                      borderColor: "var(--border)",
                      borderRadius: 10,
                    }}
                  />
                  <Area
                    dataKey="value"
                    name="Updates"
                    stroke="var(--tintMid,#a273ff)"
                    strokeWidth={2.5}
                    fill="url(#activity)"
                    isAnimationActive={false}
                  />
                </AreaChart>
              </ResponsiveContainer>
            </div>
          </>
        ) : (
          <p>
            Set a chapter in <Link to="/chapters">Chapter Manager</Link> to
            start recording daily activity. Imported progress counts in the
            overview.
          </p>
        )}
        <small>
          Only changes you make count. Undo removes a change. Moving from chapter 10 to 15 adds 5 to your progress, even if you skipped chapters.
        </small>
        {m.leaders.length > 0 && (
          <>
            <h3>Most updated</h3>
            {m.leaders.map((r) => (
              <Link className="row between" key={r.id} to={"/title/" + r.id}>
                <span>{r.name}</span>
                <strong>{r.value}</strong>
              </Link>
            ))}
          </>
        )}
      </section>
      <div className="insightGrid">
        <Breakdown name="Release coverage" rows={m.gaps} filter="coverage" tone="mint" />
        <Breakdown name="Reading status" rows={s.statuses} filter="status" />
        <Breakdown
          name="Formats"
          rows={m.formats}
          filter="format"
          tone="blue"
        />
        <Breakdown
          name="Publication status"
          rows={m.publications}
          filter="publication"
          tone="amber"
        />
        <Breakdown
          name="Top genres"
          rows={m.genres}
          filter="genres"
          empty="Match titles or assign genres to see your preferences."
        />
        <Breakdown
          name="Top tags"
          rows={m.tags}
          filter="tags"
          tone="mint"
          empty="Your most common tags will appear here."
        />
        <Breakdown
          name={
            "Ratings · " +
            m.rated +
            " rated" +
            (s.average ? " · " + s.average + " avg" : "")
          }
          rows={s.ratings.filter((x) => x.name !== "Unrated")}
          filter="rating"
          tone="amber"
          empty="No ratings yet. Rate any title to see your distribution."
        />
      </div>
    </div>
  );
}
