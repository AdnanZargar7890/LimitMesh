# LimitMesh clients

Install from this checkout. Each client submits a key, token cost and API credential to `POST /api/ratelimit/check`. A successful check spends the tokens. Treat a false result as a denial and handle transport or authorization errors separately. Retrying after a timeout can spend tokens twice.

| Runtime | Installation from the repository root | Call |
| --- | --- | --- |
| Java 21 | `./mvnw -f sdk/java/pom.xml install`, then depend on `dev.limitmesh:limitmesh-client:1.5.1` | `new dev.limitmesh.client.LimitMesh(URI.create(url), secret).check("exports", 1)` |
| Python 3.9+ | `python -m pip install ./sdk/python` | `from limitmesh import LimitMesh` then `LimitMesh(url, secret).check("exports", 1)` |
| Node.js 18+ | `npm install ./sdk/node` | `import { LimitMesh } from "@limitmesh/client"` then `await new LimitMesh(url, secret).check("exports", 1)` |
| Go 1.22+ | Add `replace github.com/AdnanZargar7890/LimitMesh/sdk/go => /absolute/path/to/sdk/go` to your app's go.mod, import the module and run `go mod tidy` | `allowed, err := (limitmesh.Client{URL: url, APIKey: secret}).Check(ctx, "exports", 1)` |

Use the API origin for `url`, for example `http://127.0.0.1:8080` during development. Keep the credential on the server and use HTTPS in deployment. See [managed credentials](../docs/API.md#managed-credentials-and-decisions).
