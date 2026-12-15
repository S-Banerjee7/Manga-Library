import {
  BarChart,
  Bar,
  XAxis,
  YAxis,
  Tooltip,
  ResponsiveContainer,
} from "recharts";
import { type Stats, useData } from "./api";
import { Totals } from "./library";
export default function Analytics() {
  const { data } = useData<Stats>("analytics");
  if (!data) return <div className="skeleton" />;
  return (
    <div className="stack">
      <Totals s={data} />
      {[data.ratings, data.statuses].map((d, i) => (
        <div className="panel" key={i}>
          <h2>{i ? "Reading status" : "Personal ratings"}</h2>
          {d.length ? (
            <ResponsiveContainer width="100%" height={250}>
              <BarChart data={d}>
                <XAxis
                  dataKey="name"
                  tick={{ fontSize: 11, fill: "#a3a3b1" }}
                />
                <YAxis allowDecimals={false} />
                <Tooltip contentStyle={{ background: "#191726", border: 0 }} />
                <Bar dataKey="value" fill="#9967f9" radius={[5, 5, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          ) : (
            <p>No data yet</p>
          )}
        </div>
      ))}
    </div>
  );
}
