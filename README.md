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
        api["HTTP API · Spring Boot / Java 21<br/>Resolve policies and evaluate budgets"]
        redis[("Redis · Optional shared state<br/>Counters and expiry")]
        ui -->|HTTP / JSON| api
        api -->|Redis backend · Lua scripts| redis
    end
    operator -->|Browser| ui
    caller -->|POST /api/ratelimit/check| api
    api -->|200 or 429| caller
    monitor["Monitoring system"] -->|HTTP · Actuator health and metrics| api
    classDef service fill:#132236,color:#fff,stroke:#64748b
    classDef data fill:#d9fa82,color:#11230d,stroke:#719618
    class ui,api service
    class redis data
```

**Where counters live.** The standard check endpoint uses [RateLimiterService](src/main/java/dev/bnacar/limitmesh/ratelimit/RateLimiterService.java), which keeps counters in each JVM. The separate [Redis-backed service](src/main/java/dev/bnacar/limitmesh/ratelimit/LimitMeshService.java) supports shared state and falls back to local counters during a Redis outage. Starting Redis alone still leaves the standard HTTP check with per-instance budgets.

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

- **API explorer** — Open [Swagger UI](http://localhost:8080/swagger-ui/index.html) or load the [OpenAPI schema](http://localhost:8080/v3/api-docs).
- **Dashboard** — From `examples/web-dashboard`, run `npm ci` followed by `npm run dev`. Open [localhost:5173](http://localhost:5173) with the API running on port 8080.
- **Containers** — Run `docker compose up --build` for the API and Redis. Check [service health](http://localhost:8080/actuator/health). Configure credentials and allowed client addresses for your deployment.
- **Tests** — Run `./mvnw test` with Docker available for Testcontainers. See the [load testing guide](LOAD-TESTING.md) for Gatling scenarios.

[Client examples](docs/examples/) · [Design decisions](docs/adr/) · [Deployment](docs/deployment/) · [Operations](docs/runbook/) · [Release history](CHANGELOG.md)

## Project credits

LimitMesh builds on [Burhanettin Nacar’s original project](https://github.com/uppnrise). The original project credits GitHub Copilot for development assistance. See the [MIT license](LICENSE.md) for copyright and terms.
