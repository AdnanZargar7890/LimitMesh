<h1 align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="examples/web-dashboard/public/brand/limitmesh-lockup-dark.svg">
    <img src="examples/web-dashboard/public/brand/limitmesh-lockup-light.svg" alt="LimitMesh" width="360">
  </picture>
</h1>

<p align="center">Give each customer, route, or workload a request budget.</p>

<p align="center">
  <a href="#make-a-decision">Quick start</a> ·
  <a href="#container-architecture">Architecture</a> ·
  <a href="docs/API.md">HTTP API</a> ·
  <a href="CONFIGURATION.md">Configuration</a> ·
  <a href="examples/web-dashboard/README.md">Dashboard</a>
</p>

## Make a decision

Suppose a tenant can export ten reports in a burst. Before starting an export, your application asks LimitMesh to spend one token from `tenant:42:exports`. A lightweight report can cost one token and a larger job can cost several. Your application decides whether to start the work or ask the caller to retry.

Run the API locally with Java 21. This example uses in-memory counters and the development credentials in [application.properties](src/main/resources/application.properties).

```sh
./mvnw spring-boot:run -Dspring-boot.run.arguments=--ratelimiter.redis.enabled=false
```

In Windows PowerShell, use `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--ratelimiter.redis.enabled=false"`. In a second terminal, send a request from the same machine.

```sh
curl -i http://127.0.0.1:8080/api/ratelimit/check \
  -H 'Content-Type: application/json' \
  -d '{"key":"tenant:42:exports","tokens":1,"apiKey":"api-key-1"}'
```

| HTTP status | What your application should do |
| --- | --- |
| `200` | Start the export when the response contains `"allowed": true`. |
| `429` | Defer the export. The requested cost exceeds the available budget. |
| `503` | The shared store is unavailable. Defer work. A timed-out debit may already have run. |
| `401` or `403` | Check the API credential or the client IP rules. |

The default bucket holds **10 tokens** and refills at **2 tokens per second**. Try requesting 11 tokens to see a denial even with a full bucket. Keep the key stable across requests that should share a budget.

## Container architecture

**C4 Level 2** · The browser dashboard is optional. A calling service can use the HTTP API directly.

```mermaid
flowchart TB
    operator([Operator])
    caller["Calling service<br/>Enforces the decision"]
    subgraph system["LimitMesh"]
        ui["Web dashboard · React + TypeScript<br/>Inspect usage and edit rules"]
        api["HTTP API replicas · Spring Boot / Java 21<br/>Resolve policies and evaluate budgets"]
        redis[("Redis primary and replica<br/>Budgets, rules, credentials and history")]
        ui -->|HTTP / JSON| api
        api -->|Atomic Lua decisions| redis
        api -->|Discover primary| sentinel["Redis Sentinel"]
        sentinel -->|Monitor and promote| redis
    end
    operator -->|Browser| ui
    caller -->|POST /api/ratelimit/check| api
    api -->|200 or 429| caller
    api -->|Optional OTLP traces| collector["OpenTelemetry collector"]
    monitor["Monitoring system"] -->|HTTP · Actuator health and metrics| api
    classDef service fill:#132236,color:#fff,stroke:#64748b
    classDef data fill:#d9fa82,color:#11230d,stroke:#719618
    class ui,api service
    class redis data
```

**Shared or local budgets.** Redis is enabled by default. Point every replica at the same store. The [decision script](src/main/resources/scripts/decision.lua) uses Redis time and evaluates the applicable budgets in one operation. The shared HTTP check returns 503 when Redis is unavailable. Disabling Redis gives each JVM an independent budget for local development.

**Operations.** Set `LIMITMESH_ADMIN_PASSWORD` before starting the service to enable admin sign-in and configuration writes. Use TLS outside localhost. The [dashboard](examples/web-dashboard/README.md) needs Redis for managed credentials and historical analytics. Exact, wildcard and default rules refresh on other replicas about once per second. Adaptive measurements are local to each replica.

**Upgrading to 1.5.0.** Java imports now use `dev.limitmesh`. Redis counters use a new layout. Plan a coordinated cutover because existing balances start fresh. Replace development keys and restrict client addresses before exposing the service. See the [API](docs/API.md), [client SDKs](sdk/README.md) and [two-replica test](PERFORMANCE.md).

![LimitMesh dashboard](docs/screenshots/dashboard.png)

## Choose a policy

| Workload | Policy | Behavior |
| --- | --- | --- |
| Interactive requests | Token bucket | Save unused capacity for short bursts. |
| Rolling quotas | Sliding window | Count requests over a moving interval. |
| Calendar-style quotas | Fixed window | Reset the count at each window boundary. |
| Downstream jobs | Leaky bucket | Drain accumulated demand at a steady rate. |
| Tenant and route limits | [Composite](examples/composite-rate-limiting.md) | Combine multiple checks in one decision. |

Start with [key and wildcard rules](CONFIGURATION.md). Add [geographic rules](docs/GEOGRAPHIC_RATE_LIMITING.md) for regional budgets or [adaptive limits](docs/ADAPTIVE_RATE_LIMITING.md) for changing traffic conditions.

## Run and inspect

- **API explorer** — Open [the Scalar API explorer](http://localhost:8080/swagger-ui/index.html) or load the [OpenAPI schema](http://localhost:8080/v3/api-docs).
- **Dashboard** — From `examples/web-dashboard`, run `npm ci` followed by `npm run dev -- --host 127.0.0.1`. Open [the local dashboard](http://127.0.0.1:5173) and select **Simulate burst** to explore rate limiting offline. Sign in with the API running on port 8080 to view live traffic.
- **Containers** — Run `docker compose up -d --wait` for the published v1.5.4 [dashboard](http://127.0.0.1:3000), API and Redis. For the offline demo alone, run `docker compose up -d dashboard`. Check [API health](http://127.0.0.1:8080/actuator/health) and follow the [Docker guide](DOCKER.md) for sign-in and local client addresses.
- **Tests** — Run `./mvnw test` with Docker available for Testcontainers. See the [load testing guide](LOAD-TESTING.md) for Gatling scenarios.

[Client examples](docs/examples/) · [Design decisions](docs/adr/) · [Deployment](docs/deployment/) · [Operations](docs/runbook/) · [CI/CD checks](CI-CD.md) · [Release history](CHANGELOG.md)

## Project credits

LimitMesh builds on [Burhanettin Nacar’s original project](https://github.com/uppnrise). The original project credits GitHub Copilot for development assistance. See the [MIT license](LICENSE.md) for copyright and terms.
