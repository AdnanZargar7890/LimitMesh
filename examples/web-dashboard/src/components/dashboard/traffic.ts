export type Sample = { at: number; allowed: number; rejected: number; elapsed?: number };
export type KeyRow = Sample & { key: string; algorithm: string };
export const step = 5000;

// Synthetic fixed-window traffic. One window per sample, with independent key limits.
const rules = [
  ["checkout-api", 240],
  ["mobile-app", 195],
  ["search-api", 170],
  ["web-client", 155],
  ["inventory-sync", 110],
  ["analytics-worker", 80],
] as const;

export function simulate(at: number, minutes: number, bursts: number[]) {
  const keys: KeyRow[] = rules.map(([key]) => ({
    key,
    algorithm: "Fixed window",
    allowed: 0,
    rejected: 0,
    at,
  }));
  const data = Array.from({ length: (minutes * 60000) / step }, (_, i) => {
    const t = at - (minutes * 60000 - (i + 1) * step);
    const x = t / step;
    const extra = bursts.filter((b) => t <= b && t > b - 3 * step).length;
    const point = { at: t, allowed: 0, rejected: 0 };
    const load = 0.72 + 0.22 * Math.sin(x / 4) + 0.17 * Math.cos(x / 9) + 0.09 * Math.sin(x * 1.7);
    rules.forEach(([, limit], j) => {
      const requested = Math.round(
        limit * Math.max(0.08, load + 0.47 * Math.sin(x / 2.3 + j) + extra * 0.85),
      );
      const allowed = Math.min(requested, limit);
      const rejected = requested - allowed;
      point.allowed += allowed;
      point.rejected += rejected;
      keys[j].allowed += allowed;
      keys[j].rejected += rejected;
    });
    return point;
  });
  return { keys, data };
}

// Live counters are cumulative. A restart resets the baseline instead of creating a spike.
export function intervals(samples: Sample[]) {
  return samples.slice(1).map(({ at, allowed, rejected }, i) => ({
    at,
    elapsed: at - samples[i].at,
    allowed: Math.max(0, allowed - samples[i].allowed),
    rejected: Math.max(0, rejected - samples[i].rejected),
  }));
}
