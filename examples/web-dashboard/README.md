# LimitMesh dashboard

Start Redis and the [API](../../README.md) with Redis enabled. Set `LIMITMESH_ADMIN_PASSWORD` in the API environment before startup. Use a unique development password and keep the dev server on loopback.

From this directory run `npm ci` and `npm run dev -- --host 127.0.0.1`. Open [the dashboard](http://127.0.0.1:5173) and sign in as `admin`. Vite proxies requests to localhost port 8080. For deployment run `npm run build`, serve `dist` over HTTPS and proxy the same routes as [Vite](vite.config.ts).

Use **API Keys** to create or rotate a credential. Copy the secret when issued. Send checks to populate history, then inspect hourly totals in **Analytics**. The algorithm simulator runs in the browser. Its timings measure local simulation. Use the [two-replica test](../../PERFORMANCE.md) for API measurements.

| Usage | Management |
| --- | --- |
| ![Dashboard](../../docs/screenshots/dashboard.png) | ![API keys](../../docs/screenshots/api-keys.png) |
| ![Analytics](../../docs/screenshots/analytics.png) | ![Rules](../../docs/screenshots/configuration.png) |
| ![Load testing](../../docs/screenshots/load-testing.png) | ![Algorithm simulator](../../docs/screenshots/algorithms.png) |

Run `npm run lint` and `npm run build` before shipping.
