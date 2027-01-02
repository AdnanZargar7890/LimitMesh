# LimitMesh delivery checks

[CI/CD Pipeline](.github/workflows/ci-cd.yml) runs on pull requests to main and develop, pushes to those branches, version tags, a nightly schedule at 02:17 UTC and manual dispatches.

| Check | PR | main | develop | v* tag | Nightly |
| --- | --- | --- | --- | --- | --- |
| Maven verification, JaCoCo, dashboard audit, lint and build | Yes | Yes | Yes | Yes | Yes |
| SpotBugs and PMD | Yes | Yes | Yes | Yes | Yes |
| Maven and dashboard Snyk scans | Trusted | Yes | Yes | Yes | Yes |
| API explorer npm audit and Snyk scan | Trusted | Yes | Yes | Yes | Yes |
| OWASP Dependency Check | No | No | No | Required | No |
| API and dashboard builds and Trivy for AMD64 and ARM64 | Yes | Yes | Yes | Yes | Yes |
| Standalone Java runtime builds and Trivy for AMD64 and ARM64 | No | No | No | Yes | No |
| Gatling basic | No | Yes | No | Yes | Yes |
| Gatling stress | No | No | No | Yes | Yes |
| Aggregate quality gate | Yes | Yes | Yes | Yes | Yes |
| Publish scanned images to GHCR | No | No | No | Yes | No |

## What blocks publication

- The Maven build requires tests and at least 50% instruction and branch coverage. The dashboard runs npm audit at low severity, lint and a production build. Codecov upload runs on trusted events.
- SpotBugs at medium priority and above and PMD quickstart findings fail the job. The SpotBugs filter documents the specific shared Spring dependencies. Checkstyle archives its full report. The gate rejects errors, missing Java files and increases over the per-file, per-rule warning counts recorded at 6e7f595. New files start at zero. The baseline includes 15,323 existing style warnings, mostly indentation. Lower entries when fixing existing warnings.
- Snyk tests the Maven and dashboard manifests at low severity. Each step preserves its outcome so both reports can be archived. Missing credentials, failed scans and findings fail the final Snyk step. Fork and Dependabot PRs run without repository secrets and skip Snyk and Codecov upload. The push after merge must pass Snyk.
- [Image validation](.github/workflows/runtime-image.yml) builds native images and scans the exported archives. Trivy blocks fixable vulnerabilities at all severities, including unknown. The existing policy excludes issues with no available fix. Each image has a separate SARIF report. Trusted pushes also upload to GitHub code scanning.
- The aggregate gate checks every expected job result, including skipped or cancelled required jobs. To enforce this on merges, require **Quality Gate** in the repository ruleset. This workflow does not edit repository settings.
- Each dashboard candidate must also pass the [container smoke test](scripts/test-dashboard-image.sh). It checks the read-only non-root server, built assets, browser routes and API proxy against a disposable test server.
- Only version tag pushes can publish. The publication job downloads all six scanned archives from the same run and publishes without rebuilding. It verifies both Linux architectures for each manifest. The GHCR package uses tags `<version>` for the API, `runtime-<commit>` for the Java runtime and `dashboard-<version>` for the dashboard. Stable releases also update the API and dashboard major.minor aliases.

## Running and investigating checks

Use **Actions → CI/CD Pipeline → Run workflow** for on-demand validation. Both performance scenarios are enabled by default. Select the OWASP option for a full manual check. Manual runs build and scan the application, standalone runtime and dashboard on both architectures without publishing. Every release tag requires OWASP independently of manual options. A skipped scan, scanner failure, missing report or finding at CVSS 7 or higher blocks publication.

Maven installs a pinned Node and npm toolchain under the build directory and packages the local Scalar browser distribution using the lockfile in `tools/swagger-ui`. Only the assembled assets are packaged. The OWASP scan includes the generated JavaScript and its npm manifest and lockfile alongside the Maven dependencies.

The install tree pins `@unhead/vue` to 2.1.17 to remove the optional tooling path through unplugin to picomatch (SNYK-JS-PICOMATCH-23050693). Scalar ships a prebuilt browser script, so this override only affects npm installation. The build checks both the lockfile and browser source map for those packages. Revisit the override when upstream removes or fixes the dependency.

Configure SNYK_TOKEN and CODECOV_TOKEN in GitHub Actions secrets. NVD_API_KEY is optional. Without it, OWASP downloads the public NVD CVE 2.0 data feeds. Both paths enforce the same CVSS threshold and fail the job if the scanner fails.

Inspect test-results, static-analysis, security-scan-results, trivy reports and gatling-reports on the run page. Gatling sends authenticated development requests to a temporary API with Redis. The reports contain measured responses. Inspect the failing job before the aggregate job.

Reproduce the Java checks locally with Java 21 and Docker available.

```sh
./mvnw clean verify
./mvnw clean compile spotbugs:check
./mvnw pmd:check
./mvnw checkstyle:checkstyle
java scripts/CheckStyleBudget.java
```

## Remediation

[Auto-remediation](.github/workflows/snyk-cli-remediation.yml) uses the [local workflow](.github/workflows/snyk-remediate.reusable.yml) and a [licensed TypeScript engine](scripts/remediate/NOTICE.md) at the triggering commit. Pushes to main produce dry-run reports. Monday at 03:00 UTC and explicit live dispatches can propose fixes via PRs. Live runs manage failure alerts. An optional SNYK_REMEDIATION_PAT allows generated PRs to trigger CI. Review these changes before merging. Remediation reports do not replace the blocking Snyk checks.
