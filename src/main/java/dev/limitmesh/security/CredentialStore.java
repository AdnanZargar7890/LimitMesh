package dev.limitmesh.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

@Service
@ConditionalOnProperty(name = "ratelimiter.redis.enabled", havingValue = "true", matchIfMissing = true)
public class CredentialStore {
    public enum Tier {
        STARTER(20, 5), TEAM(200, 50), BUSINESS(2000, 500);
        public final int capacity;
        public final int rate;
        Tier(int capacity, int rate) {
            this.capacity = capacity;
            this.rate = rate;
        }
    }

    public record Credential(String id, String name, String tenant, Tier tier, int capacity, int refillRate,
                             Instant createdAt, Instant expiresAt, boolean active) {}
    public record Issued(Credential credential, String secret) {}
    private record Stored(Credential credential, String digest) {}

    private static final String KEYS = "limitmesh:credentials:v1";
    private static final DefaultRedisScript<Long> REPLACE = new DefaultRedisScript<>("""
        if redis.call('HGET', KEYS[1], ARGV[1]) ~= ARGV[2] then return 0 end
        redis.call('HSET', KEYS[1], ARGV[1], ARGV[3])
        return 1
        """, Long.class);
    private final SecureRandom random = new SecureRandom();
    private final StringRedisTemplate redis;
    private final JsonMapper mapper = new JsonMapper();

    public CredentialStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    private static String digest(String secret) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(secret.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public Credential authenticate(String secret) {
        if (secret == null || !secret.matches("lm_[a-f0-9]{32}_[A-Za-z0-9_-]{43}")) {
            return null;
        }
        String id = secret.substring(3, 35);
        String stored = redis.<String, String>opsForHash().get(KEYS, id);
        if (stored == null) {
            return null;
        }
        Stored entry = mapper.readValue(stored, Stored.class);
        Credential key = entry.credential();
        if (!key.active() || (key.expiresAt() != null && !key.expiresAt().isAfter(Instant.now()))) {
            return null;
        }
        return MessageDigest.isEqual(HexFormat.of().parseHex(entry.digest()), HexFormat.of().parseHex(digest(secret)))
            ? key : null;
    }

    public List<Credential> list() {
        return redis.<String, String>opsForHash().values(KEYS).stream()
            .map(json -> mapper.readValue(json, Stored.class).credential())
            .sorted(java.util.Comparator.comparing(Credential::createdAt).reversed()).toList();
    }

    public Issued issue(String name, String tenant, Tier tier, int capacity, int rate, Instant expiry) {
        if (name == null || name.isBlank() || name.length() > 100 || tenant == null
                || !tenant.matches("[a-zA-Z0-9_-]{1,64}") || tier == null || capacity <= 0 || rate <= 0
                || (expiry != null && !expiry.isAfter(Instant.now()))) {
                    throw new IllegalArgumentException("Invalid key");
                }
        var tenants = redis.<String, String>opsForHash();
        if (!Boolean.TRUE.equals(tenants.putIfAbsent("limitmesh:tiers", tenant, tier.name()))
                && !tier.name().equals(tenants.get("limitmesh:tiers", tenant))) {
            throw new IllegalArgumentException("Tenant already has another tier");
        }
        String id = UUID.randomUUID().toString().replace("-", "");
        String secret = generate(id);
        var credential = new Credential(id, name, tenant, tier, capacity, rate, Instant.now(), expiry, true);
        String json = mapper.writeValueAsString(new Stored(credential, digest(secret)));
        if (!Boolean.TRUE.equals(redis.opsForHash().putIfAbsent(KEYS, id, json))) {
            throw new IllegalStateException("Duplicate credential");
        }
        return new Issued(credential, secret);
    }

    private String generate(String id) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return "lm_" + id + "_" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public Issued change(String id, String operation) {
        String previous = redis.<String, String>opsForHash().get(KEYS, id);
        if (previous == null) {
            return null;
        }
        var entry = mapper.readValue(previous, Stored.class);
        var key = entry.credential();
        boolean active = switch (operation) {
            case "activate" -> true;
            case "deactivate" -> false;
            case "rotate" -> key.active();
            default -> throw new IllegalArgumentException("Unknown operation");
        };
        var next = new Credential(id, key.name(), key.tenant(), key.tier(), key.capacity(), key.refillRate(),
            key.createdAt(), key.expiresAt(), active);
        String secret = "rotate".equals(operation) ? generate(id) : null;
        var value = new Stored(next, secret == null ? entry.digest() : digest(secret));
        if (!Long.valueOf(1).equals(redis.execute(REPLACE, List.of(KEYS), id, previous, mapper.writeValueAsString(value)))) {
            return null;
        }
        return new Issued(next, secret);
    }

    public void delete(String id) {
        redis.opsForHash().delete(KEYS, id);
    }
}
