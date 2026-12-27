package dev.limitmesh.ratelimit;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import jakarta.annotation.PreDestroy;

/**
 * LimitMesh service that uses Redis as primary backend
 * with automatic fallback to in-memory when Redis is unavailable.
 */
@Service
@Primary
@ConditionalOnProperty(name = "ratelimiter.redis.enabled", havingValue = "true", matchIfMissing = true)
public class LimitMeshService {
    
    private final ConfigurationResolver configurationResolver;
    private final RateLimiterBackend primaryBackend;
    private final RateLimiterBackend fallbackBackend;
    @SuppressWarnings("PMD.AvoidUsingVolatile") // Publish independent snapshots across request and worker threads.
    private volatile boolean usingFallback = false;
    
    @Autowired
    public LimitMeshService(
            ConfigurationResolver configurationResolver,
            RedisTemplate<String, Object> redisTemplate) {
        this.configurationResolver = configurationResolver;
        this.primaryBackend = new RedisRateLimiterBackend(redisTemplate);
        this.fallbackBackend = new InMemoryRateLimiterBackend();
    }
    
    // Constructor for testing
    public LimitMeshService(
            ConfigurationResolver configurationResolver,
            RateLimiterBackend primaryBackend,
            RateLimiterBackend fallbackBackend) {
        this.configurationResolver = configurationResolver;
        this.primaryBackend = primaryBackend;
        this.fallbackBackend = fallbackBackend;
    }
    
    public boolean isAllowed(String key, int tokens) {
        if (tokens <= 0) {
            return false;
        }
        
        RateLimitConfig config = configurationResolver.resolveConfig(key);
        RateLimiterBackend backend = primaryBackend instanceof RedisRateLimiterBackend ? primaryBackend : getAvailableBackend();
        try {
            RateLimiter rateLimiter = backend.getRateLimiter(key, config);
            boolean allowed = rateLimiter.tryConsume(tokens);
            usingFallback = java.util.Objects.equals(backend, fallbackBackend);
            return allowed;
        } catch (RuntimeException ex) {
            if (!java.util.Objects.equals(backend, fallbackBackend)) {
                usingFallback = true;
                try {
                    RateLimiter fallbackLimiter = fallbackBackend.getRateLimiter(key, config);
                    return fallbackLimiter.tryConsume(tokens);
                } catch (RuntimeException fallbackEx) {
                    return false;
                }
            }
            return false;
        }
    }
    
    /**
     * Get the currently available backend, with fallback logic.
     */
    private RateLimiterBackend getAvailableBackend() {
        // Check if primary backend (Redis) is available
        if (primaryBackend.isAvailable()) {
            if (usingFallback) {
                // We were using fallback but Redis is back - log the recovery
                usingFallback = false;
            }
            return primaryBackend;
        } else {
            if (!usingFallback) {
                // We just switched to fallback - log the failure
                usingFallback = true;
            }
            return fallbackBackend;
        }
    }
    
    /**
     * Check if currently using Redis backend.
     */
    public boolean isUsingRedis() {
        return !usingFallback && primaryBackend.isAvailable();
    }
    
    /**
     * Check if currently using fallback backend.
     */
    public boolean isUsingFallback() {
        return usingFallback || !primaryBackend.isAvailable();
    }
    
    /**
     * Get the number of active rate limiters in current backend.
     */
    public int getActiveBucketCount() {
        return getAvailableBackend().getActiveCount();
    }
    
    /**
     * Clear all rate limiters from all backends.
     */
    public void clearAllBuckets() {
        primaryBackend.clear();
        fallbackBackend.clear();
        configurationResolver.clearCache();
    }
    
    RedisBudget budget(String key, RateLimitConfig config) {
        return (RedisBudget) primaryBackend.getRateLimiter(key, config);
    }

    @PreDestroy
    public void shutdown() {
        if (fallbackBackend instanceof InMemoryRateLimiterBackend) {
            ((InMemoryRateLimiterBackend) fallbackBackend).shutdown();
        }
    }
}
