import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { AreaChart, Area, CartesianGrid, Legend, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import { Card } from "@/components/ui/card";
import { AdminSession } from "@/components/AdminSession";
import { rateLimiterApi } from "@/services/rateLimiterApi";

interface Hour { timestamp: string; allowed: number; denied: number; durationMs: number }

function History() {
  const [hours, setHours] = useState(24);
  const {data, isLoading, isError} = useQuery({
    queryKey: ["history", hours],
    queryFn: () => rateLimiterApi.adminRequest<Hour[]>("/admin/history?hours=" + hours),
    refetchInterval: 30000,
  });
  const rows = data ?? [];
  const allowed = rows.reduce((sum, item) => sum + item.allowed, 0);
  const denied = rows.reduce((sum, item) => sum + item.denied, 0);
  const duration = rows.reduce((sum, item) => sum + item.durationMs, 0);
  const total = allowed + denied;
  const csv = ["hour,allowed,denied,total_ms", ...rows.map(r =>
    [r.timestamp, r.allowed, r.denied, r.durationMs].join(","))].join("\n");

  return <div className="space-y-6">
    <div className="flex flex-wrap items-center justify-between gap-4">
      <h1 className="text-3xl font-bold">Request history</h1>
      <select aria-label="Time range" className="rounded-md border bg-background p-2" value={hours}
        onChange={event => setHours(Number(event.target.value))}>
        <option value={24}>24 hours</option><option value={168}>7 days</option><option value={720}>30 days</option>
      </select>
    </div>
    {isLoading && <p>Loading decisions…</p>}
    {isError && <p role="alert">History unavailable. Check Redis and your admin session.</p>}
    {data && !total && <p>No decisions recorded in this period.</p>}
    {total > 0 && <>
      <div className="grid gap-4 md:grid-cols-3">
        {[["Allowed", allowed.toLocaleString()], ["Rate limited", denied.toLocaleString()],
          ["Mean response time", (duration / total).toFixed(2) + " ms"]].map(([label, value]) =>
            <Card key={label} className="p-5"><p>{label}</p><strong className="text-2xl">{value}</strong></Card>)}
      </div>
      <Card className="space-y-4 p-5">
        <div className="flex justify-between"><h2 className="font-semibold">Decisions per active hour</h2>
          <a className="underline" download="limitmesh-history.csv" href={"data:text/csv;charset=utf-8," + encodeURIComponent(csv)}>Export CSV</a>
        </div>
        <ResponsiveContainer width="100%" height={320}>
          <AreaChart data={rows}>
            <CartesianGrid vertical={false} strokeDasharray="3 3" />
            <XAxis dataKey="timestamp" tickFormatter={value => new Date(value).toLocaleString()} minTickGap={50} />
            <YAxis allowDecimals={false} />
            <Tooltip labelFormatter={value => new Date(value).toLocaleString()} />
            <Legend />
            <Area dataKey="allowed" stackId="requests" stroke="#059669" fill="#34d399" />
            <Area dataKey="denied" stackId="requests" stroke="#dc2626" fill="#f87171" />
          </AreaChart>
        </ResponsiveContainer>
      </Card>
    </>}
  </div>;
}

export default function Analytics() {
  return <AdminSession><History /></AdminSession>;
}
