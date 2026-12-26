package dev.limitmesh.client;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import tools.jackson.databind.json.JsonMapper;

public final class LimitMesh {
    private final URI endpoint;
    private final String apiKey;
    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = new JsonMapper();

    public LimitMesh(URI base, String apiKey) {
        this.endpoint = base.resolve("/api/ratelimit/check");
        this.apiKey = apiKey;
    }

    public boolean check(String key, int tokens) throws IOException, InterruptedException {
        String body = json.writeValueAsString(Map.of("key", key, "tokens", tokens, "apiKey", apiKey));
        var request = HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(2))
            .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build();
        var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200 && response.statusCode() != 429) {
            throw new IOException("LimitMesh HTTP " + response.statusCode());
        }
        var allowed = json.readTree(response.body()).path("allowed");
        if (!allowed.isBoolean() || allowed.booleanValue() != (response.statusCode() == 200)) {
            throw new IOException("Invalid LimitMesh response");
        }
        return allowed.booleanValue();
    }
}
