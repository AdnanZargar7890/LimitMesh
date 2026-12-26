package dev.limitmesh.ratelimit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.dao.DataAccessException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RedisConnectionFailureTest {

    @Mock
    private RedisTemplate<String, Object> redisTemplate;

    private LimitMeshService limitMeshService;
    private RateLimiterBackend redisBackend;
    private RateLimiterBackend fallbackBackend;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        
        // Create backends
        redisBackend = new RedisRateLimiterBackend(redisTemplate);
        fallbackBackend = new InMemoryRateLimiterBackend();
        
        // Create service with mocked Redis
        ConfigurationResolver resolver = new ConfigurationResolver(new RateLimiterConfiguration());
        limitMeshService = new LimitMeshService(resolver, redisBackend, fallbackBackend);
    }

    @Test
    void testRedisConnectionFailureDetection() {
        // Mock Redis ping to throw exception
        when(redisTemplate.execute(ArgumentMatchers.<org.springframework.data.redis.core.RedisCallback<Object>>any()))
            .thenThrow(new DataAccessException("Connection failed") {});
        
        assertFalse(redisBackend.isAvailable());
    }

    @Test
    void testFallbackToInMemoryWhenRedisUnavailable() {
        // Mock Redis operations to fail
        when(redisTemplate.execute(ArgumentMatchers.<org.springframework.data.redis.core.RedisCallback<Object>>any()))
            .thenThrow(new DataAccessException("Connection failed") {});
        when(redisTemplate.execute(
            ArgumentMatchers.<org.springframework.data.redis.core.script.RedisScript<Object>>any(),
            ArgumentMatchers.<String>anyList(),
            ArgumentMatchers.<Object[]>any()))
            .thenThrow(new DataAccessException("Connection failed") {});
        
        String key = "test:fallback";
        
        // Service should fallback to in-memory and still work
        assertTrue(limitMeshService.isUsingFallback());
        assertTrue(limitMeshService.isAllowed(key, 5));
        assertTrue(limitMeshService.isAllowed(key, 5));
        assertFalse(limitMeshService.isAllowed(key, 1));
    }

    @Test
    void testRedisRecovery() {
        // Test basic behavior change from fallback to primary backend
        // We can't easily test the dynamic switching in unit tests,
        // but we can verify the basic concepts
        
        String key = "test:recovery";
        
        // This test verifies the general recovery concept
        // Real recovery testing would be done in integration tests
        assertTrue(fallbackBackend.isAvailable());
        assertNotNull(fallbackBackend.getRateLimiter(key, new RateLimitConfig(10, 2)));
    }

    @Test
    void testRedisTokenBucketExceptionHandling() {
        // Test that the RedisTokenBucket properly handles exceptions
        // This is a more focused test than trying to mock all Redis interactions
        
        // Create a RedisTokenBucket with a null template to force exceptions
        RedisTokenBucket redisTokenBucket = new RedisTokenBucket("test:key", 10, 2, null);
        
        // Should handle null RedisTemplate gracefully
        assertThrows(RuntimeException.class, () -> redisTokenBucket.tryConsume(5));
        assertThrows(RuntimeException.class, () -> redisTokenBucket.getCurrentTokens());
    }

    @Test
    void testInMemoryBackendAlwaysAvailable() {
        InMemoryRateLimiterBackend inMemoryBackend = new InMemoryRateLimiterBackend();
        assertTrue(inMemoryBackend.isAvailable());
        
        // Should work normally
        RateLimitConfig config = new RateLimitConfig(10, 2);
        RateLimiter limiter = inMemoryBackend.getRateLimiter("test:key", config);
        assertTrue(limiter.tryConsume(5));
        assertEquals(5, limiter.getCurrentTokens());
    }

    @Test
    void testFallbackBehaviorWithMultipleKeys() {
        // Mock Redis to fail
        when(redisTemplate.execute(ArgumentMatchers.<org.springframework.data.redis.core.RedisCallback<Object>>any()))
            .thenThrow(new DataAccessException("Connection failed") {});
        
        String key1 = "test:key1";
        String key2 = "test:key2";
        
        // Should use fallback for both keys
        assertTrue(limitMeshService.isUsingFallback());
        
        // Each key should have independent limits in fallback mode
        assertTrue(limitMeshService.isAllowed(key1, 10));
        assertTrue(limitMeshService.isAllowed(key2, 10));
        
        assertFalse(limitMeshService.isAllowed(key1, 1));
        assertFalse(limitMeshService.isAllowed(key2, 1));
    }

    @Test
    void testFallbackWhenPrimaryThrowsDuringConsume() {
        RateLimiterBackend primaryBackend = mock(RateLimiterBackend.class);
        RateLimiterBackend fallbackBackend = mock(RateLimiterBackend.class);
        RateLimiter failingLimiter = mock(RateLimiter.class);
        RateLimiter fallbackLimiter = mock(RateLimiter.class);

        when(primaryBackend.isAvailable()).thenReturn(true);
        when(primaryBackend.getRateLimiter(anyString(), any(RateLimitConfig.class))).thenReturn(failingLimiter);
        when(failingLimiter.tryConsume(anyInt())).thenThrow(new RuntimeException("Primary backend failure"));

        when(fallbackBackend.getRateLimiter(anyString(), any(RateLimitConfig.class))).thenReturn(fallbackLimiter);
        when(fallbackLimiter.tryConsume(anyInt())).thenReturn(true);

        ConfigurationResolver resolver = new ConfigurationResolver(new RateLimiterConfiguration());
        LimitMeshService service = new LimitMeshService(
            resolver, primaryBackend, fallbackBackend);

        assertTrue(service.isAllowed("test:runtime-fallback", 1));
        verify(primaryBackend).getRateLimiter(anyString(), any(RateLimitConfig.class));
        verify(fallbackBackend).getRateLimiter(anyString(), any(RateLimitConfig.class));
        verify(failingLimiter).tryConsume(1);
        verify(fallbackLimiter).tryConsume(1);
    }

    @Test
    void testFallbackFailureReturnsFalse() {
        RateLimiterBackend primaryBackend = mock(RateLimiterBackend.class);
        RateLimiterBackend fallbackBackend = mock(RateLimiterBackend.class);
        RateLimiter failingLimiter = mock(RateLimiter.class);
        RateLimiter fallbackLimiter = mock(RateLimiter.class);

        when(primaryBackend.isAvailable()).thenReturn(true);
        when(primaryBackend.getRateLimiter(anyString(), any(RateLimitConfig.class))).thenReturn(failingLimiter);
        when(failingLimiter.tryConsume(anyInt())).thenThrow(new RuntimeException("Primary backend failure"));

        when(fallbackBackend.getRateLimiter(anyString(), any(RateLimitConfig.class))).thenReturn(fallbackLimiter);
        when(fallbackLimiter.tryConsume(anyInt())).thenThrow(new RuntimeException("Fallback backend failure"));

        ConfigurationResolver resolver = new ConfigurationResolver(new RateLimiterConfiguration());
        LimitMeshService service = new LimitMeshService(
            resolver, primaryBackend, fallbackBackend);

        assertFalse(service.isAllowed("test:fallback-failure", 1));
        verify(primaryBackend).getRateLimiter(anyString(), any(RateLimitConfig.class));
        verify(fallbackBackend).getRateLimiter(anyString(), any(RateLimitConfig.class));
    }

    @Test
    void testFallbackBackendExceptionReturnsFalse() {
        RateLimiterBackend primaryBackend = mock(RateLimiterBackend.class);
        RateLimiterBackend fallbackBackend = mock(RateLimiterBackend.class);
        RateLimiter failingLimiter = mock(RateLimiter.class);

        when(primaryBackend.isAvailable()).thenReturn(false);
        when(fallbackBackend.getRateLimiter(anyString(), any(RateLimitConfig.class))).thenReturn(failingLimiter);
        when(failingLimiter.tryConsume(anyInt())).thenThrow(new RuntimeException("Fallback failure"));

        ConfigurationResolver resolver = new ConfigurationResolver(new RateLimiterConfiguration());
        LimitMeshService service = new LimitMeshService(
            resolver, primaryBackend, fallbackBackend);

        assertFalse(service.isAllowed("test:fallback-backend-failure", 1));
        verify(fallbackBackend).getRateLimiter(anyString(), any(RateLimitConfig.class));
        verify(primaryBackend).isAvailable();
    }

    @Test
    void testRedisBackendClearOperation() {
        var cursor = scanResult("key1", "key2");
        redisBackend.clear();
        verify(redisTemplate).unlink("key1");
        verify(redisTemplate).unlink("key2");
        verify(cursor).close();
    }

    @SuppressWarnings("unchecked")
    private org.springframework.data.redis.core.Cursor<String> scanResult(String... keys) {
        org.springframework.data.redis.core.Cursor<String> cursor = mock(org.springframework.data.redis.core.Cursor.class);
        var iterator = java.util.List.of(keys).iterator();
        when(cursor.hasNext()).thenAnswer(invocation -> iterator.hasNext());
        when(cursor.next()).thenAnswer(invocation -> iterator.next());
        when(redisTemplate.scan(any(org.springframework.data.redis.core.ScanOptions.class))).thenReturn(cursor);
        return cursor;
    }

    @Test
    void testRedisBackendActiveCountOperation() {
        var cursor = scanResult("key1", "key2", "key3");
        assertEquals(3, redisBackend.getActiveCount());
        verify(cursor).close();
    }

    @Test
    void testRedisBackendHandlesExceptionsGracefully() {
        when(redisTemplate.scan(any(org.springframework.data.redis.core.ScanOptions.class)))
            .thenThrow(new DataAccessException("Connection error") {});

        // Should not throw exceptions
        assertDoesNotThrow(() -> redisBackend.clear());
        assertEquals(0, redisBackend.getActiveCount());
    }
}
