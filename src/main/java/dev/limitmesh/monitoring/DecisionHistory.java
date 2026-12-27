package dev.limitmesh.monitoring;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

@Component
@Order(2)
@ConditionalOnProperty(name = "ratelimiter.redis.enabled", havingValue = "true", matchIfMissing = true)
public final class DecisionHistory extends OncePerRequestFilter {
    private static final String PREFIX = "limitmesh:{history}:";
    private static final DefaultRedisScript<Long> RECORD = new DefaultRedisScript<>("""
        redis.call('HINCRBY', KEYS[1], ARGV[1], 1)
        redis.call('HINCRBY', KEYS[1], 'duration', ARGV[2])
        redis.call('EXPIRE', KEYS[1], 2678400)
        if ARGV[3] ~= '' then
            redis.call('LPUSH', KEYS[2], ARGV[3])
            redis.call('LTRIM', KEYS[2], 0, 99)
            redis.call('EXPIRE', KEYS[2], 2678400)
        end
        return 1
        """, Long.class);

    public record Event(Instant timestamp, String trace, int status, long durationMs) {}
    public record Hour(Instant timestamp, long allowed, long denied, long durationMs) {}
    private final StringRedisTemplate redis;
    private final JsonMapper mapper = new JsonMapper();

    public DecisionHistory(org.springframework.beans.factory.ObjectProvider<StringRedisTemplate> provider) {
        this.redis = provider.getIfAvailable();
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return redis == null || !"/api/ratelimit/check".equals(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        long start = System.nanoTime();
        chain.doFilter(request, response);
        int status = response.getStatus();
        if (status != 200 && status != 429) {
            return;
        }
        long duration = (System.nanoTime() - start) / 1_000_000;
        String id = (String) request.getAttribute("limitmesh.credential");
        Instant now = Instant.now();
        try {
            String event = id == null ? "" : mapper.writeValueAsString(
                new Event(now, response.getHeader("X-Trace-ID"), status, duration));
            redis.execute(RECORD, List.of(PREFIX + now.getEpochSecond() / 3600, PREFIX + "events:" + id),
                status == 200 ? "allowed" : "denied", Long.toString(duration), event);
        } catch (RuntimeException failure) {
            LoggerFactory.getLogger(DecisionHistory.class).warn("Decision history write failed", failure);
        }
    }

    public List<Event> events(String id) {
        return redis.opsForList().range(PREFIX + "events:" + id, 0, 99).stream()
            .map(value -> mapper.readValue(value, Event.class)).toList();
    }

    public List<Hour> hours(int count) {
        if (count < 1 || count > 720) {
            throw new IllegalArgumentException("Invalid time range");
        }
        long end = Instant.now().getEpochSecond() / 3600;
        var rows = new java.util.ArrayList<Hour>();
        for (long hour = end - count + 1; hour <= end; hour++) {
            Map<String, String> row = redis.<String, String>opsForHash().entries(PREFIX + hour);
            if (!row.isEmpty()) {
                rows.add(new Hour(Instant.ofEpochSecond(hour * 3600),
                Long.parseLong(row.getOrDefault("allowed", "0")), Long.parseLong(row.getOrDefault("denied", "0")),
                Long.parseLong(row.getOrDefault("duration", "0"))));
            }
        }
        return rows;
    }
}
