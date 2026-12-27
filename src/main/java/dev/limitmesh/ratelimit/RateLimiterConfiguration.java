package dev.limitmesh.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.Map;
import java.util.LinkedHashMap;

@Configuration
@ConfigurationProperties(prefix = "ratelimiter")
public class RateLimiterConfiguration {
    
    // Default configuration
    private int capacity = 10;
    private int refillRate = 2;
    private long cleanupIntervalMs = 60000; // 60 seconds
    private RateLimitAlgorithm algorithm = RateLimitAlgorithm.TOKEN_BUCKET;
    
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<SharedPolicies> policies;

    public void update(java.util.function.Consumer<RateLimiterConfiguration> change) {
        SharedPolicies shared = policies == null ? null : policies.getIfAvailable();
        if (shared == null) {
            change.accept(this);
        }
        else {
            shared.update(change);
        }
    }

    // Per-key overrides: key -> config properties
    @SuppressWarnings("PMD.AvoidUsingVolatile") // Publish independent snapshots across request and worker threads.
    private volatile Map<String, KeyConfig> keys = new LinkedHashMap<>();
    
    // Pattern-based configurations: pattern -> config properties
    @SuppressWarnings("PMD.AvoidUsingVolatile") // Publish independent snapshots across request and worker threads.
    private volatile Map<String, KeyConfig> patterns = new LinkedHashMap<>();
    
    public static class KeyConfig {
        private int capacity;
        private int refillRate;
        private Long cleanupIntervalMs;
        private RateLimitAlgorithm algorithm;
        
        public int getCapacity() {
            return capacity;
        }
        
        public void setCapacity(int capacity) {
            this.capacity = capacity;
        }
        
        public int getRefillRate() {
            return refillRate;
        }
        
        public void setRefillRate(int refillRate) {
            this.refillRate = refillRate;
        }
        
        public Long getCleanupIntervalMs() {
            return cleanupIntervalMs;
        }
        
        public void setCleanupIntervalMs(Long cleanupIntervalMs) {
            this.cleanupIntervalMs = cleanupIntervalMs;
        }
        
        public RateLimitAlgorithm getAlgorithm() {
            return algorithm;
        }
        
        public void setAlgorithm(RateLimitAlgorithm algorithm) {
            this.algorithm = algorithm;
        }
    }
    
    // Default getters and setters
    public synchronized int getCapacity() {
        return capacity;
    }
    
    public synchronized void setCapacity(int capacity) {
        this.capacity = capacity;
    }
    
    public synchronized int getRefillRate() {
        return refillRate;
    }
    
    public synchronized void setRefillRate(int refillRate) {
        this.refillRate = refillRate;
    }
    
    public synchronized long getCleanupIntervalMs() {
        return cleanupIntervalMs;
    }
    
    public synchronized void setCleanupIntervalMs(long cleanupIntervalMs) {
        this.cleanupIntervalMs = cleanupIntervalMs;
    }
    
    public synchronized RateLimitAlgorithm getAlgorithm() {
        return algorithm;
    }
    
    public synchronized void setAlgorithm(RateLimitAlgorithm algorithm) {
        this.algorithm = algorithm;
    }
    
    // Per-key and pattern configuration getters and setters
    public Map<String, KeyConfig> getKeys() {
        return new LinkedHashMap<>(keys);
    }
    
    public void setKeys(Map<String, KeyConfig> keys) {
        this.keys = keys != null ? new LinkedHashMap<>(keys) : new LinkedHashMap<>();
    }
    
    public Map<String, KeyConfig> getPatterns() {
        return new LinkedHashMap<>(patterns);
    }
    
    public void setPatterns(Map<String, KeyConfig> patterns) {
        this.patterns = patterns != null ? new LinkedHashMap<>(patterns) : new LinkedHashMap<>();
    }
    
    // Methods for safe modification of keys and patterns
    public synchronized void putKey(String key, KeyConfig config) {
        var updated = new LinkedHashMap<>(this.keys);
        updated.put(key, config);
        this.keys = updated;
    }
    
    public synchronized KeyConfig removeKey(String key) {
        var updated = new LinkedHashMap<>(this.keys);
        KeyConfig removed = updated.remove(key);
        this.keys = updated;
        return removed;
    }
    
    public synchronized void putPattern(String pattern, KeyConfig config) {
        var updated = new LinkedHashMap<>(this.patterns);
        updated.put(pattern, config);
        this.patterns = updated;
    }
    
    public synchronized KeyConfig removePattern(String pattern) {
        var updated = new LinkedHashMap<>(this.patterns);
        KeyConfig removed = updated.remove(pattern);
        this.patterns = updated;
        return removed;
    }
    
    /**
     * Get the default rate limit configuration.
     */
    public synchronized RateLimitConfig getDefaultConfig() {
        return new RateLimitConfig(capacity, refillRate, cleanupIntervalMs, algorithm);
    }
}
