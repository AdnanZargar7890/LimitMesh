# Shared budget and recovery test

The [test driver](tests/ha/check.mjs) alternates 12 workers across two Java API containers. They spend one fixed-window budget through a Redis primary with one replica and one Sentinel. The driver also checks policy propagation and credential lifecycle across instances.

## Reproduce locally

Use Docker Compose, a Java 21 JDK and Node.js 20+. Set `LIMITMESH_ADMIN_PASSWORD` to a temporary lab password in your shell. Run from the repository root in an isolated development environment. The failover option pauses the lab primary.

```sh
./mvnw package
docker compose -f tests/ha/compose.yaml up -d --force-recreate --renew-anon-volumes
node tests/ha/check.mjs --failover
docker compose -f tests/ha/compose.yaml down -v
```

## Local measurement

On December 26, 2026, a local Docker Desktop run admitted **100** of 1,200 checks and denied **1,100**. The driver measured 250 checks/s and 91.97 ms p95 end-to-end latency across both outcomes. After the primary paused, both API checks succeeded as expected in 6.61 seconds. The promoted replica preserved the exhausted budget.

This short run is a correctness check under contention. Throughput depends on host resources, network, key distribution and the allowed-to-denied ratio. Replication is asynchronous and recent debits can be lost on failover. The lab uses a single Sentinel for convenience. Production requires redundant monitoring and a tested quorum. Recreate the lab before each failover run.

See [Gatling scenarios](LOAD-TESTING.md) for longer workloads.
