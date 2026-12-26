package dev.limitmesh.controller;

import dev.limitmesh.monitoring.DecisionHistory;
import dev.limitmesh.security.CredentialStore;
import java.time.Instant;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin")
@ConditionalOnProperty(name = "ratelimiter.redis.enabled", havingValue = "true", matchIfMissing = true)
public class CredentialController {
    public record Create(String name, String tenant, CredentialStore.Tier tier,
                         int capacity, int refillRate, Instant expiresAt) {}

    private final CredentialStore store;
    private final DecisionHistory history;

    public CredentialController(CredentialStore store, DecisionHistory history) {
        this.store = store;
        this.history = history;
    }

    @GetMapping("/credentials")
    public List<CredentialStore.Credential> list() {
        return store.list();
    }

    @PostMapping("/credentials")
    public CredentialStore.Issued create(@RequestBody Create request) {
        return store.issue(request.name(), request.tenant(), request.tier(), request.capacity(),
            request.refillRate(), request.expiresAt());
    }

    @PostMapping("/credentials/{id}/{operation}")
    public ResponseEntity<CredentialStore.Issued> change(@PathVariable("id") String id, @PathVariable("operation") String operation) {
        var result = store.change(id, operation);
        return result == null ? ResponseEntity.status(409).build() : ResponseEntity.ok(result);
    }

    @DeleteMapping("/credentials/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") String id) {
        store.delete(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/credentials/{id}/events")
    public List<DecisionHistory.Event> events(@PathVariable("id") String id) {
        return history.events(id);
    }

    @GetMapping("/history")
    public List<DecisionHistory.Hour> history(@RequestParam(name = "hours", defaultValue = "24") int hours) {
        return history.hours(hours);
    }
}
