import { useEffect, useState } from "react";
import {
  Activity,
  ArrowUpRight,
  Check,
  CircleSlash,
  Clock3,
  FlaskConical,
  KeyRound,
  RotateCcw,
  Zap,
} from "lucide-react";
import { useQuery } from "@tanstack/react-query";
import { Link } from "@/lib/router";
import { Card } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { StatCard } from "@/components/dashboard/StatCard";
import { ActivityFeed } from "@/components/dashboard/ActivityFeed";
import { AdaptiveStatusCard } from "@/components/dashboard/AdaptiveStatusCard";
import { ApiHealthCheck } from "@/components/ApiHealthCheck";
import { useApp } from "@/contexts/AppContext";
import { rateLimiterApi } from "@/services/rateLimiterApi";
import { useKeyboardShortcuts, dashboardShortcuts } from "@/hooks/useKeyboardShortcuts";
import { Decisions, TrafficChart, format } from "@/components/dashboard/TrafficChart";
import { intervals, simulate, step, type Sample, type KeyRow } from "@/components/dashboard/traffic";

function Keys({ rows }: { rows: KeyRow[] }) {
  return (
    <Card className="panel">
      <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
        <h2>Key activity</h2>
        <span className="text-xs text-muted-foreground">{rows.length} tracked keys</span>
      </div>
      <div className="max-h-80 overflow-auto">
        <table className="key-table">
          <thead>
            <tr>
              <th>Key</th>
              <th>Algorithm</th>
              <th>Allowed</th>
              <th>Rejected</th>
              <th>Last active</th>
            </tr>
          </thead>
          <tbody>
            {rows.map((row) => (
              <tr key={row.key}>
                <td>
                  <KeyRound size={14} className="mr-2 inline text-muted-foreground" />
                  {row.key}
                </td>
                <td>{row.algorithm}</td>
                <td>{format(row.allowed)}</td>
                <td>{format(row.rejected)}</td>
                <td>{row.at ? new Date(row.at).toLocaleTimeString("en-GB") : "—"}</td>
              </tr>
            ))}
          </tbody>
        </table>
        {!rows.length && (
          <p className="p-5 text-center text-sm text-muted-foreground">No key activity yet.</p>
        )}
      </div>
    </Card>
  );
}

function Overview({
  demo,
  data,
  keys,
  minutes,
  setMinutes,
  burst,
  reset,
  connected,
}: {
  demo: boolean;
  data: Sample[];
  keys: KeyRow[];
  minutes: number;
  setMinutes: (m: number) => void;
  burst?: () => void;
  reset?: () => void;
  connected?: boolean;
}) {
  const allowed = data.reduce((sum, p) => sum + p.allowed, 0);
  const rejected = data.reduce((sum, p) => sum + p.rejected, 0);
  const total = allowed + rejected;
  const tail = data.slice(-24);
  const duration = data.reduce((ms, p) => ms + (p.elapsed ?? step), 0) / 1000;
  return (
    <div className="overview">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <div className="flex flex-wrap items-center gap-3">
            <h1>Traffic overview</h1>
            {demo ? (
              <span className="source">
                <FlaskConical size={13} /> Demo mode
              </span>
            ) : (
              <span className="source">{connected ? "Live" : "Disconnected"}</span>
            )}
          </div>
          <p className="mt-1.5 text-sm text-muted-foreground">
            {demo
              ? "Simulated traffic across six keys, with limits reset every 5 seconds."
              : "Traffic recorded this session. Key counts show server totals."}
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          {reset && (
            <Button variant="ghost" size="icon" aria-label="Reset simulation" onClick={reset}>
              <RotateCcw />
            </Button>
          )}
          <label className="range">
            <Clock3 size={15} />
            <select
              aria-label="Traffic time range"
              value={minutes}
              onChange={(e) => setMinutes(Number(e.target.value))}
            >
              {[1, 5, 10].map((m) => (
                <option key={m} value={m}>
                  Last {m} min
                </option>
              ))}
            </select>
          </label>
          {demo ? (
            <Button onClick={burst}>
              <Zap />
              Simulate burst
            </Button>
          ) : (
            <Button asChild>
              <Link to="/load-testing">
                Load testing
                <ArrowUpRight />
              </Link>
            </Button>
          )}
        </div>
      </div>
      <div className="metrics" aria-live="polite">
        <StatCard
          icon={Activity}
          label="Total requests"
          value={format(total)}
          color="var(--blue)"
          values={tail.map((p) => p.allowed + p.rejected)}
        />
        <StatCard
          icon={Check}
          label="Allowed"
          value={format(allowed)}
          color="var(--allowed)"
          values={tail.map((p) => p.allowed)}
        />
        <StatCard
          icon={CircleSlash}
          label="Rejected"
          value={format(rejected)}
          color="var(--rejected)"
          values={tail.map((p) => p.rejected)}
        />
        <StatCard
          icon={Zap}
          label="Requests / sec"
          value={duration ? (total / duration).toFixed(1) : "—"}
          color="var(--violet)"
          values={tail.map((p, i) => {
            const recent = tail.slice(Math.max(0, i - 3), i + 1);
            return recent.reduce((sum, v) => sum + v.allowed + v.rejected, 0) / recent.length;
          })}
        />
      </div>
      <div className="plots">
        <TrafficChart data={data} />
        <Decisions allowed={allowed} rejected={rejected} />
      </div>
      <Keys rows={keys} />
    </div>
  );
}

function Demo() {
  const [minutes, setMinutes] = useState(5);
  const [at, setAt] = useState(() => Math.floor(Date.now() / step) * step);
  const [bursts, setBursts] = useState<number[]>([]);
  const [start] = useState(at);
  const { keys, data } = simulate(at, minutes, bursts);
  return (
    <Overview
      demo
      data={data}
      keys={keys}
      minutes={minutes}
      setMinutes={setMinutes}
      burst={() => {
        const next = at + 3 * step;
        setAt(next);
        setBursts((times) => [...times, next].slice(-40));
      }}
      reset={
        bursts.length
          ? () => {
              setAt(start);
              setBursts([]);
            }
          : undefined
      }
    />
  );
}

function Live() {
  const { realtimeMetrics, isConnected } = useApp();
  const [minutes, setMinutes] = useState(5);
  const [samples, setSamples] = useState<Sample[]>([]);
  const active = useQuery({
    queryKey: ["dashboard-keys"],
    queryFn: () => rateLimiterApi.getActiveKeys(),
    refetchInterval: 30000,
  });
  useEffect(() => {
    if (!realtimeMetrics) return;
    const point = {
      at: Date.now(),
      allowed: realtimeMetrics.totalAllowedRequests,
      rejected: realtimeMetrics.totalDeniedRequests,
    };
    setSamples((prev) => [...prev, point].slice(-121));
  }, [realtimeMetrics]);
  const algorithms = new Map(active.data?.keys.map((k) => [k.key, k.algorithm]));
  const keys = Object.entries(realtimeMetrics?.keyMetrics ?? {})
    .map(([key, m]) => ({
      key,
      at: m.lastAccessTime,
      algorithm: algorithms.get(key)?.replace(/_/g, " ") ?? "—",
      allowed: m.allowedRequests,
      rejected: m.deniedRequests,
    }))
    .sort((a, b) => b.at - a.at);
  return (
    <div className="space-y-5">
      <Overview
        demo={false}
        keys={keys}
        connected={isConnected}
        data={intervals(
          samples.filter(
            (sample) => sample.at >= samples[samples.length - 1].at - minutes * 60000 - step / 2,
          ),
        )}
        minutes={minutes}
        setMinutes={setMinutes}
      />
      <ActivityFeed />
      <ApiHealthCheck />
      <div className="grid items-start gap-5 xl:grid-cols-2">
        <Card className="panel space-y-3">
          <h2>Active keys by algorithm</h2>
          {active.isError && <p role="alert">Could not load active keys.</p>}
          {active.data && <p>{active.data.activeKeys} active keys</p>}
          {Array.from(new Set(algorithms.values())).map((name) => (
            <div key={name} className="flex justify-between border-t pt-3 text-sm">
              {name?.replace(/_/g, " ")}
              <strong>{active.data?.keys.filter((k) => k.active && k.algorithm === name).length}</strong>
            </div>
          ))}
        </Card>
        <AdaptiveStatusCard />
      </div>
    </div>
  );
}

export default function Dashboard() {
  useKeyboardShortcuts(dashboardShortcuts);
  const { signedIn } = useApp();
  return signedIn ? <Live /> : <Demo />;
}
