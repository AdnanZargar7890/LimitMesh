package dev.limitmesh.ratelimit;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import dev.limitmesh.ratelimit.CompositeRateLimitConfig.LimitDefinition;

/** Atomic policy evaluation. A single script checks and spends every applicable budget. */
final class RedisBudget implements RateLimiter {
    private static final DefaultRedisScript<List<Object>> SCRIPT = new DefaultRedisScript<>();
    private static final org.springframework.data.redis.serializer.JacksonJsonRedisSerializer<List<Object>> RESULTS =
        new org.springframework.data.redis.serializer.JacksonJsonRedisSerializer<>(RedisScriptResultTypes.objectList());
    static {
        SCRIPT.setLocation(new ClassPathResource("scripts/decision.lua"));
        SCRIPT.setResultType(RedisScriptResultTypes.objectList());
    }

    record Decision(boolean allowed, int remaining, long resetMs, long retryMs, List<Integer> before) {}

    private final RedisTemplate<String, Object> redis;
    private final String prefix;
    private final String key;
    private final RateLimitConfig config;

    RedisBudget(RedisTemplate<String, Object> redis, String prefix, String key, RateLimitConfig config) {
        this.redis = redis;
        this.prefix = prefix;
        this.key = key;
        this.config = config;
    }

    Decision check(int cost) {
        var primary = new LimitDefinition("primary", config.getAlgorithm(), getCapacity(), getRefillRate());
        if (config.getAlgorithm() == RateLimitAlgorithm.COMPOSITE) {
            return check(cost, new CompositeRateLimitConfig(List.of(
                new LimitDefinition("primary", RateLimitAlgorithm.TOKEN_BUCKET, getCapacity(), getRefillRate()),
                new LimitDefinition("burst", RateLimitAlgorithm.SLIDING_WINDOW, Math.max(1, getCapacity()/2), getRefillRate())
            ), CombinationLogic.ALL_MUST_PASS));
        }
        return check(cost, new CompositeRateLimitConfig(List.of(primary), CombinationLogic.ALL_MUST_PASS));
    }

    Decision check(int cost, CompositeRateLimitConfig policy) {
        List<String> keys = new ArrayList<>();
        List<String> args = new ArrayList<>();
        args.add(Integer.toString(cost));
        args.add(policy.getCombinationLogic().name());
        Map<String, Double> weights = policy.getWeights() == null ? Map.of() : policy.getWeights();
        for (var limit : policy.getLimits()) {
            String scope = "GLOBAL".equals(limit.getScope()) ? "global" : "key:" + key;
            if (key.startsWith("managed:") && "TENANT".equals(limit.getScope())) {
                scope = key.substring(0, key.lastIndexOf(':'));
            }
            // All components of one policy must share a hash slot for atomic Redis Cluster execution.
            String slot = policy.getLimits().size() > 1 || "GLOBAL".equals(limit.getScope())
                ? "composite" : Integer.toHexString(key.hashCode());
            keys.add(prefix + "{" + slot + "}:" + scope.length() + ":" + scope + ":" +
                limit.getAlgorithm() + ":" + limit.getName());
            args.add(limit.getAlgorithm().name());
            args.add(Integer.toString(limit.getCapacity()));
            args.add(Integer.toString(Math.max(1, limit.getRefillRate())));
            args.add(Double.toString(weights.getOrDefault(limit.getName(), limit.getWeight())));
        }
        List<Object> values = redis.execute(SCRIPT, StringRedisSerializer.UTF_8,
            RESULTS, keys, args.toArray());
        if (values == null || values.size() != 4 + keys.size()) {
            throw new IllegalStateException("Missing Redis decision");
        }
        return new Decision(values.get(0).equals(1L), ((Number) values.get(1)).intValue(),
            ((Number) values.get(2)).longValue(), ((Number) values.get(3)).longValue(),
            values.stream().skip(4).map(value -> ((Number) value).intValue()).toList());
    }

    @Override
    public boolean tryConsume(int tokens) { return tokens > 0 && check(tokens).allowed(); }
    @Override
    public int getCurrentTokens() { return check(0).remaining(); }
    @Override
    public int getCapacity() { return config.getCapacity(); }
    @Override
    public int getRefillRate() { return config.getRefillRate(); }
    @Override
    public long getLastRefillTime() { return System.currentTimeMillis(); }
}
