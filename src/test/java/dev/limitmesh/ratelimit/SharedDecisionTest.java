package dev.limitmesh.ratelimit;

import dev.limitmesh.TestcontainersConfiguration;
import dev.limitmesh.security.CredentialStore;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {"ratelimiter.redis.enabled=true", "ratelimiter.geographic.enabled=false"})
@Import(TestcontainersConfiguration.class)
class SharedDecisionTest {
    @Autowired RedisTemplate<String, Object> redis;
    @Autowired StringRedisTemplate strings;
    @Autowired RateLimiterService service;
    @Autowired CredentialStore keys;
    @Autowired SharedPolicies policies;

    @Test
    void twoReplicasShareTheHttpServiceBudget() {
        String key = UUID.randomUUID().toString();
        var config = service.getKeyConfiguration(key);
        var peer = new RedisRateLimiterBackend(redis).getRateLimiter(key, config);
        assertTrue(service.decide(key, config.getCapacity()).allowed());
        assertFalse(peer.tryConsume(1));
    }

    @Test
    void everyAlgorithmSharesState() {
        for (var algorithm : RateLimitAlgorithm.values()) {
            String key = UUID.randomUUID().toString();
            var config = new RateLimitConfig(2, 1, 60000, algorithm);
            var first = new RedisRateLimiterBackend(redis).getRateLimiter(key, config);
            var second = new RedisRateLimiterBackend(redis).getRateLimiter(key, config);
            assertTrue(first.tryConsume(algorithm == RateLimitAlgorithm.COMPOSITE ? 1 : 2));
            assertFalse(second.tryConsume(1), algorithm.name());
        }
    }

    @Test
    void denialCannotDebitAnotherComponent() {
        String key = UUID.randomUUID().toString();
        var policy = new CompositeRateLimitConfig(List.of(
            new CompositeRateLimitConfig.LimitDefinition("a", RateLimitAlgorithm.FIXED_WINDOW, 5, 1),
            new CompositeRateLimitConfig.LimitDefinition("b", RateLimitAlgorithm.FIXED_WINDOW, 2, 1)
        ), CombinationLogic.ALL_MUST_PASS);
        var composite = new CompositeRateLimiterService(service);
        assertTrue(composite.checkCompositeRateLimit(key, 2, policy).isAllowed());
        assertFalse(composite.checkCompositeRateLimit(key, 1, policy).isAllowed());
        assertEquals(List.of(3, 0), service.sharedBudget(key, new RateLimitConfig(5, 1)).check(0, policy).before());
    }

    @Test
    void rotationAndRevocationReachAnotherInstance() {
        var peer = new CredentialStore(strings);
        var issued = keys.issue("client", "test", CredentialStore.Tier.STARTER, 5, 1, null);
        String id = issued.credential().id();
        assertNotNull(peer.authenticate(issued.secret()));
        var rotated = keys.change(id, "rotate");
        assertNull(peer.authenticate(issued.secret()));
        assertNotNull(peer.authenticate(rotated.secret()));
        keys.delete(id);
        assertNull(peer.authenticate(rotated.secret()));
    }

    @Test
    void configurationSurvivesReload() {
        var config = new RateLimiterConfiguration();
        var resolver = new ConfigurationResolver(config);
        var peer = new SharedPolicies(strings, config, resolver);
        var override = new RateLimiterConfiguration.KeyConfig();
        override.setCapacity(41);
        String key = UUID.randomUUID().toString();
        resolver.resolveConfig(key);
        policies.update(current -> current.putKey(key, override));
        peer.refresh();
        assertEquals(41, resolver.resolveConfig(key).getCapacity());
        policies.update(current -> current.removeKey(key));
    }
}
