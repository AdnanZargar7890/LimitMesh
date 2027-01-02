import { useState } from "react";
import { Area, AreaChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import { Card } from "@/components/ui/card";
import type { Sample } from "./traffic";

const series = ["allowed", "rejected"] as const;
const time = new Intl.DateTimeFormat("en-GB", { hour: "2-digit", minute: "2-digit", second: "2-digit" });
export const format = (n: number) => n.toLocaleString("en-US");

export function TrafficChart({ data }: { data: Sample[] }) {
  const [hidden, setHidden] = useState("");
  return (
    <Card className="panel">
      <div className="mb-6 flex flex-wrap items-center justify-between gap-3">
        <h2>Request traffic</h2>
        <div className="flex gap-4">
          {series.map((key) => (
            <button
              key={key}
              className="series"
              aria-pressed={hidden !== key}
              onClick={() => setHidden(hidden === key ? "" : key)}
            >
              <span style={{ background: "var(--" + key + ")" }} />
              {key}
            </button>
          ))}
        </div>
      </div>
      <div className="h-60">
        {data.length < 2 ? (
          <p className="grid h-full place-items-center text-sm text-muted-foreground">
            Waiting for traffic samples…
          </p>
        ) : (
          <ResponsiveContainer width="100%" height="100%">
            <AreaChart data={data} margin={{ top: 6, right: 14, bottom: 1, left: -10 }}>
              <defs>
                {series.map((key) => (
                  <linearGradient id={key} key={key} x1="0" y1="0" x2="0" y2="1">
                    <stop offset="0%" stopColor={"var(--" + key + ")"} stopOpacity={0.19} />
                    <stop offset="100%" stopColor={"var(--" + key + ")"} stopOpacity={0.01} />
                  </linearGradient>
                ))}
              </defs>
              <CartesianGrid vertical={false} stroke="hsl(var(--border))" strokeDasharray="4 4" />
              <XAxis
                dataKey="at"
                tickFormatter={(v) => time.format(v)}
                minTickGap={22}
                tickMargin={11}
                height={35}
                tickLine={false}
                axisLine={false}
              />
              <YAxis allowDecimals={false} tickMargin={10} tickLine={false} axisLine={false} />
              <Tooltip
                labelFormatter={(v) => time.format(Number(v))}
                contentStyle={{
                  background: "hsl(var(--card))",
                  borderRadius: 10,
                  borderColor: "hsl(var(--border))",
                }}
              />
              {series.map((key) => (
                <Area
                  key={key}
                  type="monotone"
                  dataKey={key}
                  name={key === "allowed" ? "Allowed" : "Rejected"}
                  stroke={"var(--" + key + ")"}
                  hide={hidden === key}
                  strokeWidth={2.3}
                  fill={"url(#" + key + ")"}
                  isAnimationActive={false}
                />
              ))}
            </AreaChart>
          </ResponsiveContainer>
        )}
      </div>
    </Card>
  );
}

export function Decisions({ allowed, rejected }: { allowed: number; rejected: number }) {
  const total = allowed + rejected;
  const share = total ? (100 * allowed) / total : 0;
  return (
    <Card className="panel flex flex-col">
      <h2>Request outcomes</h2>
      <div className="my-auto grid place-items-center py-4">
        <div
          className="donut"
          style={{
            background: total
              ? "conic-gradient(var(--allowed) " + share + "%, var(--rejected) 0)"
              : "hsl(var(--muted))",
          }}
        >
          <div>
            <strong>{total ? share.toFixed(1) + "%" : "—"}</strong>Allowed
          </div>
        </div>
      </div>
      {series.map((key) => (
        <div key={key} className="flex items-center gap-2 py-1 text-sm capitalize text-muted-foreground">
          <span className="size-2.5 rounded-full" style={{ background: "var(--" + key + ")" }} />
          {key}
          <strong className="ml-auto font-semibold text-foreground">
            {format(key === "allowed" ? allowed : rejected)}
          </strong>
        </div>
      ))}
    </Card>
  );
}
