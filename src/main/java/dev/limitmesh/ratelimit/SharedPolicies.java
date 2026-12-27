package dev.limitmesh.ratelimit;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/** Versioned compare-and-set prevents simultaneous edits on different replicas overwriting one another. */
@Service
@ConditionalOnProperty(name = "ratelimiter.redis.enabled", havingValue = "true", matchIfMissing = true)
public class SharedPolicies {
    private static final String KEY = "limitmesh:policies:v1";
    private static final DefaultRedisScript<Long> SAVE = new DefaultRedisScript<>("""
        if (redis.call('GET', KEYS[1]) or '') ~= ARGV[1] then return 0 end
        redis.call('SET', KEYS[1], ARGV[2])
        return 1
        """, Long.class);

    private record Snapshot(int capacity, int refillRate, long cleanupIntervalMs, RateLimitAlgorithm algorithm,
            Map<String, RateLimiterConfiguration.KeyConfig> keys, Map<String, RateLimiterConfiguration.KeyConfig> patterns) {
        static Snapshot from(RateLimiterConfiguration c) {
            return new Snapshot(c.getCapacity(), c.getRefillRate(), c.getCleanupIntervalMs(),
                c.getAlgorithm(), c.getKeys(), c.getPatterns());
        }

        void apply(RateLimiterConfiguration target) {
            target.setCapacity(capacity);
            target.setRefillRate(refillRate);
            target.setCleanupIntervalMs(cleanupIntervalMs);
            target.setAlgorithm(algorithm);
            target.setKeys(keys);
            target.setPatterns(patterns);
        }
    }

    private final StringRedisTemplate redis;
    private final RateLimiterConfiguration configuration;
    private final ConfigurationResolver resolver;
    private final JsonMapper mapper = new JsonMapper();
    private String loaded;

    public SharedPolicies(StringRedisTemplate redis, RateLimiterConfiguration configuration, ConfigurationResolver resolver) {
        this.redis = redis;
        this.configuration = configuration;
        this.resolver = resolver;
    }

    @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class)
    @Scheduled(fixedDelayString = "${ratelimiter.policy-sync-ms:1000}")
    public synchronized void refresh() {
        try {
            String value = redis.opsForValue().get(KEY);
            if (value != null && !value.equals(loaded)) {
                install(value);
            }
        } catch (org.springframework.dao.DataAccessException failure) {
            // A stalled primary can leave the shared socket open after Sentinel promotes a replica.
            // Reconnect through Sentinel on the next call. Never replay a quota debit.
            if (redis.getConnectionFactory() instanceof org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory factory
                    && factory.getSentinelConfiguration() != null) {
                factory.resetConnection();
            }
            if (org.slf4j.LoggerFactory.getLogger(SharedPolicies.class).isWarnEnabled()) {
                org.slf4j.LoggerFactory.getLogger(SharedPolicies.class).warn("Policy refresh failed: {}", failure.getClass().getSimpleName());
            }
        }
    }

    private void install(String value) {
        synchronized (resolver) {
            mapper.readValue(value, Snapshot.class).apply(configuration);
            resolver.clearCache();
            loaded = value;
        }
    }

    public synchronized void update(Consumer<RateLimiterConfiguration> change) {
        for (int attempt = 0; attempt < 8; attempt++) {
            String previous = redis.opsForValue().get(KEY);
            var copy = new RateLimiterConfiguration();
            var snapshot = previous == null ? Snapshot.from(configuration) : mapper.readValue(previous, Snapshot.class);
            snapshot.apply(copy);
            change.accept(copy);
            if (copy.getCapacity() < 1 || copy.getRefillRate() < 1 || copy.getCleanupIntervalMs() < 1) {
                throw new IllegalArgumentException("Invalid defaults");
            }
            String next = mapper.writeValueAsString(Snapshot.from(copy));
            if (Long.valueOf(1).equals(redis.execute(SAVE, List.of(KEY), previous == null ? "" : previous, next))) {
                install(next);
                return;
            }
        }
        throw new IllegalStateException("Concurrent policy change");
    }
}
