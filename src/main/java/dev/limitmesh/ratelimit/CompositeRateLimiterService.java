package dev.limitmesh.ratelimit;

import dev.limitmesh.models.CompositeRateLimitResponse;
import dev.limitmesh.models.CompositeRateLimitResponse.ComponentResult;
import dev.limitmesh.models.CompositeRateLimitResponse.CombinationResult;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Service for handling composite rate limiting operations.
 * Provides detailed results for each component in the composite rate limiter.
 */
@Service
public class CompositeRateLimiterService {
    
    private record ComponentKey(String key, String name, RateLimitAlgorithm algorithm, int capacity, int rate) {}
    private final Map<ComponentKey, RateLimiter> local = new HashMap<>();
    private final Map<ComponentKey, Long> lastUse = new HashMap<>();
    private long nextCleanup;

    private final RateLimiterService rateLimiterService;
    
    public CompositeRateLimiterService(RateLimiterService rateLimiterService) {
        this.rateLimiterService = rateLimiterService;
    }
    
    /**
     * Check composite rate limits with detailed component results.
     */
    public CompositeRateLimitResponse checkCompositeRateLimit(String key, int tokens, CompositeRateLimitConfig config) {
        if (config == null) {
            // Fall back to regular rate limiting if no composite config provided
            boolean allowed = rateLimiterService.isAllowed(key, tokens);
            return createSimpleCompositeResponse(key, tokens, allowed);
        }
        
        var limits = config.getLimits();
        if (limits == null || limits.isEmpty() || limits.size() > 32) {
            throw new IllegalArgumentException("Expected 1 to 32 limits");
        }
        Map<String, Double> weights = new HashMap<>();
        for (var limit : limits) {
            if (limit == null || limit.getName() == null || limit.getName().isBlank()
                    || limit.getCapacity() < 1 || limit.getRefillRate() < 1
                    || limit.getAlgorithm() == RateLimitAlgorithm.COMPOSITE) {
                throw new IllegalArgumentException("Invalid limit");
            }
            Double weight = config.getWeights() == null ? Double.valueOf(limit.getWeight())
                : config.getWeights().getOrDefault(limit.getName(), limit.getWeight());
            if (weight == null || !Double.isFinite(weight) || weight <= 0 || weights.put(limit.getName(), weight) != null) {
                throw new IllegalArgumentException("Invalid weight or duplicate component");
            }
        }
        Map<String, ComponentResult> componentResults = new java.util.LinkedHashMap<>();
        var shared = rateLimiterService.sharedBudget(key, new RateLimitConfig(1, 1));
        boolean allowed;
        if (shared != null) {
            var result = shared.check(tokens, config);
            allowed = result.allowed();
            for (int i = 0; i < limits.size(); i++) {
                var limit = limits.get(i);
                int before = result.before().get(i);
                componentResults.put(limit.getName(), new ComponentResult(
                    before >= tokens, before, limit.getCapacity(), limit.getScope()));
            }
        } else {
            synchronized (local) {
                var components = createLimitComponents(key, config, weights);
                for (var component : components) {
                    int before = component.getCurrentTokens();
                    componentResults.put(component.getName(), new ComponentResult(before >= tokens, before,
                        component.getRateLimiter().getCapacity(), component.getScope()));
                }
                allowed = new CompositeRateLimiter(components, config.getCombinationLogic()).tryConsume(tokens);
            }
        }

        // Determine which component caused the limitation (if any)
        String limitingComponent = null;
        if (!allowed) {
            limitingComponent = findLimitingComponent(componentResults, config.getCombinationLogic());
        }
        
        // Create combination result with scoring
        CombinationResult combinationResult = createCombinationResult(
            config.getCombinationLogic(), componentResults, weights
        );
        
        return new CompositeRateLimitResponse(
            key, tokens, allowed, componentResults, limitingComponent, combinationResult
        );
    }
    
    /**
     * Create rate limiter components from configuration.
     */
    private List<LimitComponent> createLimitComponents(String baseKey, CompositeRateLimitConfig config, Map<String, Double> weights) {
        long now = System.currentTimeMillis();
        if (now >= nextCleanup) {
            lastUse.entrySet().removeIf(entry -> {
                if (now - entry.getValue() < Math.max(60000L, 1000L * entry.getKey().capacity() / entry.getKey().rate())) {
                    return false;
                }
                if (local.remove(entry.getKey()) instanceof LeakyBucket bucket) {
                    bucket.shutdown();
                }
                return true;
            });
            nextCleanup = now + 60000;
        }
        List<LimitComponent> components = new ArrayList<>();
        
        for (CompositeRateLimitConfig.LimitDefinition limitDef : config.getLimits()) {
            String scope = "GLOBAL".equals(limitDef.getScope()) ? "global" : "key:" + baseKey;
            var id = new ComponentKey(scope, limitDef.getName(), limitDef.getAlgorithm(),
                limitDef.getCapacity(), limitDef.getRefillRate());
            lastUse.put(id, now);
            RateLimiter rateLimiter = local.computeIfAbsent(id, unused -> createRateLimiterFromDefinition(limitDef));
            
            LimitComponent component = new LimitComponent(
                limitDef.getName(),
                rateLimiter,
                weights.get(limitDef.getName()),
                limitDef.getPriority(),
                limitDef.getScope()
            );
            
            components.add(component);
        }
        
        return components;
    }
    
    /**
     * Create rate limiter instance from limit definition.
     */
    private RateLimiter createRateLimiterFromDefinition(CompositeRateLimitConfig.LimitDefinition limitDef) {
        switch (limitDef.getAlgorithm()) {
            case TOKEN_BUCKET:
                return new TokenBucket(limitDef.getCapacity(), limitDef.getRefillRate());
            case SLIDING_WINDOW:
                return new SlidingWindow(limitDef.getCapacity(), limitDef.getRefillRate());
            case FIXED_WINDOW:
                return new FixedWindow(limitDef.getCapacity(), limitDef.getRefillRate());
            case LEAKY_BUCKET:
                return new LeakyBucket(limitDef.getCapacity(), limitDef.getRefillRate());
            default:
                throw new IllegalArgumentException("Unsupported algorithm in composite: " + limitDef.getAlgorithm());
        }
    }
    
    /**
     * Find which component caused the rate limiting.
     */
    private String findLimitingComponent(Map<String, ComponentResult> componentResults, CombinationLogic logic) {
        switch (logic) {
            case ALL_MUST_PASS:
            case HIERARCHICAL_AND:
            case PRIORITY_BASED:
                // Find first component that would not allow
                return componentResults.entrySet().stream()
                    .filter(entry -> !entry.getValue().isAllowed())
                    .map(Map.Entry::getKey)
                    .findFirst()
                    .orElse(null);
            case ANY_CAN_PASS:
                // If none allowed, return the first one
                return componentResults.keySet().iterator().next();
            case WEIGHTED_AVERAGE:
                // Return component with lowest score
                return componentResults.entrySet().stream()
                    .filter(entry -> !entry.getValue().isAllowed())
                    .map(Map.Entry::getKey)
                    .findFirst()
                    .orElse(null);
            default:
                return null;
        }
    }
    
    /**
     * Create combination result with scoring information.
     */
    private CombinationResult createCombinationResult(CombinationLogic logic, 
                                                     Map<String, ComponentResult> componentResults,
                                                     Map<String, Double> weights) {
        Map<String, Double> componentScores = new HashMap<>();
        double overallScore = 0.0;
        
        switch (logic) {
            case ALL_MUST_PASS:
            case HIERARCHICAL_AND:
            case PRIORITY_BASED:
                // Score is 1.0 if all pass, 0.0 if any fail
                boolean allPass = componentResults.values().stream().allMatch(ComponentResult::isAllowed);
                overallScore = allPass ? 1.0 : 0.0;
                componentResults.forEach((name, result) -> 
                    componentScores.put(name, result.isAllowed() ? 1.0 : 0.0));
                break;
                
            case ANY_CAN_PASS:
                // Score is 1.0 if any pass, 0.0 if all fail
                boolean anyPass = componentResults.values().stream().anyMatch(ComponentResult::isAllowed);
                overallScore = anyPass ? 1.0 : 0.0;
                componentResults.forEach((name, result) -> 
                    componentScores.put(name, result.isAllowed() ? 1.0 : 0.0));
                break;
                
            case WEIGHTED_AVERAGE:
                // Calculate weighted average
                double totalWeight = 0.0;
                double weightedSum = 0.0;
                
                for (Map.Entry<String, ComponentResult> entry : componentResults.entrySet()) {
                    String name = entry.getKey();
                    ComponentResult result = entry.getValue();
                    double weight = weights != null ? weights.getOrDefault(name, 1.0) : 1.0;
                    
                    totalWeight += weight;
                    double score = result.isAllowed() ? 1.0 : 0.0;
                    weightedSum += score * weight;
                    componentScores.put(name, score);
                }
                
                overallScore = totalWeight > 0 ? weightedSum / totalWeight : 0.0;
                break;
        }
        
        return new CombinationResult(logic, overallScore, componentScores);
    }
    
    /**
     * Create simple composite response for non-composite requests.
     */
    private CompositeRateLimitResponse createSimpleCompositeResponse(String key, int tokens, boolean allowed) {
        Map<String, ComponentResult> componentResults = new HashMap<>();
        componentResults.put("default", new ComponentResult(allowed, allowed ? tokens : 0, tokens, "PRIMARY"));
        
        CombinationResult combinationResult = new CombinationResult(
            CombinationLogic.ALL_MUST_PASS, 
            allowed ? 1.0 : 0.0, 
            Map.of("default", allowed ? 1.0 : 0.0)
        );
        
        return new CompositeRateLimitResponse(
            key, tokens, allowed, componentResults, allowed ? null : "default", combinationResult
        );
    }
}
