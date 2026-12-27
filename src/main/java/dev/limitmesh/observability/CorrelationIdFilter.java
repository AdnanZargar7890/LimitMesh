package dev.limitmesh.observability;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Filter that adds correlation ID to every HTTP request for distributed tracing.
 * The correlation ID is extracted from headers or generated if not present.
 */
@Component
@Order(1)
public class CorrelationIdFilter extends OncePerRequestFilter {
    
    private static final Logger logger = LoggerFactory.getLogger(CorrelationIdFilter.class);
    
    public static final String CORRELATION_ID_HEADER = "X-Correlation-ID";
    public static final String TRACE_ID_HEADER = "X-Trace-ID";
    public static final String SPAN_ID_HEADER = "X-Span-ID";
    public static final String CORRELATION_ID_MDC_KEY = "correlationId";
    public static final String TRACE_ID_MDC_KEY = "traceId";
    public static final String SPAN_ID_MDC_KEY = "spanId";

    // Correlation/trace IDs are echoed back as response headers, so incoming
    // client-supplied values must be restricted to a safe character set.
    // Rejecting anything else (e.g. CR/LF control characters) before it ever
    // reaches setHeader() prevents HTTP response splitting / header injection
    // (CWE-113); non-conforming values are treated as absent and replaced
    // with a freshly generated UUID.
    private static final Pattern SAFE_ID_PATTERN = Pattern.compile("^[a-zA-Z0-9\\-]{1,128}$");

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private io.micrometer.tracing.Tracer tracer;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                  FilterChain filterChain) throws ServletException, IOException {
        
        String correlationId = extractOrGenerateCorrelationId(request);
        String parent = request.getHeader("traceparent");
        boolean validParent = parent != null && parent.matches("00-(?!0{32}-)[a-f0-9]{32}-(?!0{16}-)[a-f0-9]{16}-[a-f0-9]{2}");
        String traceId = validParent ? parent.substring(3, 35) : extractOrGenerateTraceId(request);
        var span = tracer == null ? null : tracer.currentSpan();
        if (span != null && !isSafeId(request.getHeader(TRACE_ID_HEADER))) {
            traceId = span.context().traceId();
        }
        String spanId = span == null ? generateSpanId() : span.context().spanId();
        
        try {
            // Set MDC for this request
            MDC.put(CORRELATION_ID_MDC_KEY, correlationId);
            MDC.put(TRACE_ID_MDC_KEY, traceId);
            MDC.put(SPAN_ID_MDC_KEY, spanId);
            
            // Add headers to response for downstream services. Values are already
            // validated against SAFE_ID_PATTERN above, but CR/LF characters are
            // stripped again immediately before the sink as defense in depth against
            // HTTP response splitting / header injection (CWE-113).
            response.setHeader(CORRELATION_ID_HEADER, stripCrlf(correlationId));
            response.setHeader(TRACE_ID_HEADER, stripCrlf(traceId));
            response.setHeader(SPAN_ID_HEADER, stripCrlf(spanId.substring(0, 8)));
            String trace = traceId.replace("-", "");
            if (trace.matches("(?!0{32})[a-f0-9]{32}")) {
                String flags = validParent ? parent.substring(53) : "00";
                response.setHeader("traceparent", "00-" + trace + "-" + spanId + "-" + flags);
            }
            
            if (logger.isDebugEnabled()) {
                logger.debug("Request started with correlation_id={}, trace_id={}, span_id={}, method={}, uri={}",
                        correlationId, traceId, spanId, request.getMethod(), request.getRequestURI());
            }
            
            filterChain.doFilter(request, response);
            
        } finally {
            // Clear MDC after request processing
            MDC.clear();
            logger.debug("Request completed with correlation_id={}", correlationId);
        }
    }
    
    private String extractOrGenerateCorrelationId(HttpServletRequest request) {
        String correlationId = request.getHeader(CORRELATION_ID_HEADER);
        if (!isSafeId(correlationId)) {
            correlationId = UUID.randomUUID().toString();
        }
        return correlationId;
    }
    
    private String extractOrGenerateTraceId(HttpServletRequest request) {
        String traceId = request.getHeader(TRACE_ID_HEADER);
        if (!isSafeId(traceId)) {
            traceId = UUID.randomUUID().toString();
        }
        return traceId;
    }
    
    private boolean isSafeId(String value) {
        return value != null && SAFE_ID_PATTERN.matcher(value).matches();
    }

    /**
     * Removes CR/LF characters from a value right before it is written to an
     * HTTP response header, preventing response splitting / header injection
     * (CWE-113) even if an unexpected value ever reaches this point.
     */
    private static String stripCrlf(String value) {
        return value == null ? null : value.replaceAll("[\\r\\n]", "");
    }
    
    private String generateSpanId() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }
}
