import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";
import { execFileSync } from "node:child_process";
import { setTimeout as delay } from "node:timers/promises";

const urls = ["http://127.0.0.1:18081", "http://127.0.0.1:18082"];
const auth = "Basic " + Buffer.from("admin:" + process.env.LIMITMESH_ADMIN_PASSWORD).toString("base64");
const run = randomUUID();
async function call(index, path, body, method = body ? "POST" : "GET") {
  const response = await fetch(urls[index] + path, {
    method,
    headers: { Authorization: auth, "Content-Type": "application/json" },
    body: JSON.stringify(body),
    signal: AbortSignal.timeout(6000),
  });
  const text = await response.text();
  return { status: response.status, text, headers: response.headers };
}
const check = (index, key, tokens = 1, apiKey = "api-key-1") =>
  call(index, "/api/ratelimit/check", { key, tokens, apiKey });
const compose = (...args) => execFileSync("docker", ["compose", "-f", "tests/ha/compose.yaml", ...args],
  { encoding: "utf8" }).trim();

for (const index of [0, 1]) {
  const deadline = Date.now() + 90000;
  while (true) {
    const health = await call(index, "/actuator/health").catch(() => null);
    if (health?.status === 200) break;
    if (Date.now() > deadline) throw new Error("API failed to start: " + urls[index]);
    await delay(1000);
  }
}
const pattern = run + "*";
assert.equal((await call(0, "/api/ratelimit/config/patterns/" + pattern,
  { capacity: 100, refillRate: 1, algorithm: "FIXED_WINDOW" })).status, 200);
for (let attempt = 0; attempt < 30; attempt++) {
  if ((await call(1, "/api/ratelimit/config")).text.includes(run)) break;
  await delay(200);
}
assert.ok((await call(1, "/api/ratelimit/config")).text.includes(run));
const first = await check(0, run, 100);
assert.equal(first.status, 200);
assert.equal(first.headers.get("RateLimit-Remaining"), "0");
const second = await check(1, run);
assert.equal(second.status, 429);
assert.ok(Number(second.headers.get("Retry-After")) > 0);

const created = await call(0, "/admin/credentials", {
  name: "Benchmark", tenant: run, tier: "STARTER", capacity: 100, refillRate: 5,
});
assert.equal(created.status, 200);
const { credential, secret } = JSON.parse(created.text);
assert.equal((await check(0, run, 20, secret)).status, 200);
assert.equal((await check(1, run, 20, secret)).status, 429);
assert.equal((await call(1, "/admin/credentials/" + credential.id, undefined, "DELETE")).status, 204);
assert.equal((await check(0, run, 1, secret)).status, 401);

const times = [];
let allowed = 0;
const start = performance.now();
await Promise.all(Array.from({length: 12}, async (_, worker) => {
  for (let i = 0; i < 100; i++) {
    const before = performance.now();
    const result = await check((worker + i) % 2, run + "-shared");
    times.push(performance.now() - before);
    assert.ok([200, 429].includes(result.status), String(result.status));
    if (result.status === 200) allowed++;
  }
}));
const elapsed = performance.now() - start;
times.sort((a,b) => a - b);
console.log({ requests: times.length, allowed, denied: times.length - allowed,
  rps: Math.round(times.length * 1000 / elapsed), p95Ms: times[Math.ceil(times.length * 0.95) - 1] });
assert.equal(allowed, 100);

if (process.argv.includes("--failover")) {
  const role = () => compose("exec", "-T", "replica", "redis-cli", "role").split(/\r?\n/)[0];
  assert.equal(role(), "slave");
  assert.match(compose("exec", "-T", "replica", "redis-cli", "info", "replication"), /master_link_status:up/);
  const failoverKey = run + "-failover";
  assert.equal((await check(0, failoverKey, 100)).status, 200);
  await delay(500);
  const stopped = performance.now();
  compose("pause", "primary");
  try {
    let recovered = false;
    while (performance.now() - stopped < 50000) {
      await delay(500);
      try {
        if (role() !== "master") continue;
        const result = await check(1, failoverKey);
        if (result.status === 429 && (await check(0, run + "-new")).status === 200) {
          recovered = true;
          break;
        }
      } catch { /* The client reconnects while Sentinel promotes the replica. */ }
    }
    assert.ok(recovered, "Quota unavailable after promotion");
    console.log("Recovered with spent quota preserved after", Math.round(performance.now() - stopped), "ms");
  } finally {
    compose("unpause", "primary");
  }
}
await call(0, "/api/ratelimit/config/patterns/" + pattern, undefined, "DELETE");
