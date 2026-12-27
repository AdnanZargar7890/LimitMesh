package dev.limitmesh.ratelimit;

import org.springframework.data.redis.core.RedisTemplate;


import org.springframework.data.redis.core.ScanOptions;

/**
 * Redis-based LimitMesh backend.
 * Uses Redis for shared state across multiple application instances.
 */
public class RedisRateLimiterBackend implements RateLimiterBackend {

    private final RedisTemplate<String, Object> redisTemplate;
    private final String keyPrefix;

    public RedisRateLimiterBackend(RedisTemplate<String, Object> redisTemplate) {
        this(redisTemplate, "rate_limit:");
    }

    public RedisRateLimiterBackend(RedisTemplate<String, Object> redisTemplate, String keyPrefix) {
        this.redisTemplate = redisTemplate;
        this.keyPrefix = keyPrefix;
    }

    @Override
    public RateLimiter getRateLimiter(String key, RateLimitConfig config) {
        return new RedisBudget(redisTemplate, keyPrefix, key, config);
    }

    @Override
    public boolean isAvailable() {
        try {
            // Simple ping to check Redis connectivity
            redisTemplate.execute((org.springframework.data.redis.core.RedisCallback<Void>) connection -> {
                connection.ping();
                return null;
            });
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public void clear() {
        try (var keys = redisTemplate.scan(scanOptions())) {
            while (keys.hasNext()) {
                redisTemplate.unlink(keys.next());
            }
        } catch (org.springframework.dao.DataAccessException unavailable) {
            org.slf4j.LoggerFactory.getLogger(getClass()).warn("Could not clear Redis budgets", unavailable);
        }
    }

    private ScanOptions scanOptions() {
        return ScanOptions.scanOptions().match(keyPrefix + "*").count(256).build();
    }

    @Override
    public int getActiveCount() {
        int count = 0;
        try (var keys = redisTemplate.scan(scanOptions())) {
            while (keys.hasNext()) {
                keys.next();
                count++;
            }
        } catch (org.springframework.dao.DataAccessException unavailable) {
            return 0;
        }
        return count;
    }
}
