import { useEffect, useRef, useState } from "react";
import { useApp } from "@/contexts/AppContext";
import { Card } from "@/components/ui/card";
import type { KeyMetric } from "@/services/rateLimiterApi";

interface Event {
  key: string;
  at: number;
  allowed: number;
  rejected: number;
}

export function ActivityFeed() {
  const { realtimeMetrics } = useApp();
  const previous = useRef<Record<string, KeyMetric> | null>(null);
  const [events, setEvents] = useState<Event[]>([]);
  useEffect(() => {
    if (!realtimeMetrics) return;
    const before = previous.current;
    previous.current = realtimeMetrics.keyMetrics;
    if (!before) return;
    const recent = Object.entries(realtimeMetrics.keyMetrics)
      .map(([key, metric]) => ({
        key,
        at: metric.lastAccessTime,
        allowed: Math.max(0, metric.allowedRequests - (before[key]?.allowedRequests ?? 0)),
        rejected: Math.max(0, metric.deniedRequests - (before[key]?.deniedRequests ?? 0)),
      }))
      .filter((row) => row.allowed || row.rejected)
      .sort((a, b) => b.at - a.at);
    if (recent.length) setEvents((old) => [...recent, ...old].slice(0, 20));
  }, [realtimeMetrics]);
  return (
    <Card className="panel">
      <h2>Recent activity</h2>
      <div className="mt-3 max-h-56 divide-y overflow-auto text-sm">
        {!events.length && (
          <p className="text-muted-foreground">New decisions will appear here as requests arrive.</p>
        )}
        {events.map((event, i) => (
          <div key={i} className="flex flex-wrap items-center gap-3 py-3">
            <span className="mr-auto break-all font-medium">{event.key}</span>
            <span>{event.allowed} allowed</span>
            <span>{event.rejected} rejected</span>
            <span className="text-muted-foreground">{new Date(event.at).toLocaleTimeString("en-GB")}</span>
          </div>
        ))}
      </div>
    </Card>
  );
}
