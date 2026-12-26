export class LimitMesh {
  constructor(url, apiKey, timeoutMs = 2000) {
    this.url = new URL("/api/ratelimit/check", url);
    this.apiKey = apiKey;
    this.timeoutMs = timeoutMs;
  }

  async check(key, tokens = 1) {
    const response = await fetch(this.url, {
      method: "POST",
      redirect: "error",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({key, tokens, apiKey: this.apiKey}),
      signal: AbortSignal.timeout(this.timeoutMs),
    });
    if (![200, 429].includes(response.status)) throw new Error("LimitMesh HTTP " + response.status);
    const result = await response.json();
    if (result.allowed !== (response.status === 200)) throw new Error("Invalid LimitMesh response");
    return result.allowed;
  }
}
