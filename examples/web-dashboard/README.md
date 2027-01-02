# LimitMesh dashboard

## Docker

From the repository root run `docker compose up -d dashboard` and open [the containerized dashboard](http://127.0.0.1:3000). For the full stack, set `LIMITMESH_ADMIN_PASSWORD` in your shell or the repository root `.env` and run `docker compose up -d --wait`. Only the API receives this variable. Compose uses the published v1.5.4 images. The browser uses same-origin requests. See the [Docker guide](../../DOCKER.md) for networking and image tags.

## Classroom demo

From this directory run `npm ci` and `npm run dev -- --host 127.0.0.1`. Open [the dashboard](http://127.0.0.1:5173). The signed-out overview and **Algorithms** work without the API.

1. Choose **Last 1 min**. Six simulated keys each have a request limit that resets every five seconds.
2. Click **Simulate burst** to advance the simulation by three high-traffic windows. Compare the allowed and rejected lines. The reset button restores the initial sample.
3. Open **Algorithms**, select two policies and start the simulation to compare how each handles the same traffic.

## Live monitoring

Start Redis and the [API](../../README.md) with Redis enabled. Set `LIMITMESH_ADMIN_PASSWORD` in the API environment before startup. Use a unique development password and keep the dev server on loopback. Select **Sign in** and enter that password. The dashboard collects live samples every five seconds while open. The key table shows cumulative server counts. **Load testing** sends requests to the API.

Vite proxies requests to localhost port 8080. For deployment run `npm run build`, serve `dist` over HTTPS and proxy the same routes as [Vite](vite.config.ts).

Use **API Keys** to create or rotate a credential. Copy the secret when issued. Send checks to populate history, then inspect hourly totals in **Analytics**. The algorithm simulator runs in the browser. Its timings measure local simulation. Use the [two-replica test](../../PERFORMANCE.md) for API measurements.

The screenshots use sample data for demonstration.

| Usage | Management |
| --- | --- |
| ![Dashboard](../../docs/screenshots/dashboard.png) | ![API keys](../../docs/screenshots/api-keys.png) |
| ![Analytics](../../docs/screenshots/analytics.png) | ![Rules](../../docs/screenshots/configuration.png) |
| ![Load testing](../../docs/screenshots/load-testing.png) | ![Algorithm simulator](../../docs/screenshots/algorithms.png) |

Run `npm run lint` and `npm run build` before shipping.
