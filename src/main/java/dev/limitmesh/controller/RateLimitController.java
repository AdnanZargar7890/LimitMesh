package dev.limitmesh.controller;

import dev.limitmesh.adaptive.AdaptiveRateLimitEngine;
import dev.limitmesh.models.AdaptiveInfo;
import dev.limitmesh.models.RateLimitRequest;
import dev.limitmesh.models.RateLimitResponse;
import dev.limitmesh.models.CompositeRateLimitResponse;
import dev.limitmesh.models.GeographicRateLimitResponse;
import dev.limitmesh.ratelimit.RateLimiterService;
import dev.limitmesh.ratelimit.CompositeRateLimiterService;
import dev.limitmesh.ratelimit.RateLimitAlgorithm;
import dev.limitmesh.geo.GeographicRateLimitService;
import dev.limitmesh.security.ApiKeyService;
import dev.limitmesh.security.CredentialStore;
import dev.limitmesh.ratelimit.CompositeRateLimitConfig;
import dev.limitmesh.ratelimit.CompositeRateLimitConfig.LimitDefinition;
import dev.limitmesh.ratelimit.CombinationLogic;
import dev.limitmesh.security.IpAddressExtractor;
import dev.limitmesh.security.IpSecurityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/ratelimit")
@Tag(name = "Rate Limit", description = "Rate limiting operations for token bucket algorithm")
public class RateLimitController {
    private static final Logger logger = LoggerFactory.getLogger(RateLimitController.class);

    private final RateLimiterService rateLimiterService;
    private final CompositeRateLimiterService compositeRateLimiterService;
    private final GeographicRateLimitService geographicRateLimitService;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private CredentialStore credentials;

    private final ApiKeyService apiKeyService;
    private final IpSecurityService ipSecurityService;
    private final IpAddressExtractor ipAddressExtractor;
    private final AdaptiveRateLimitEngine adaptiveEngine;
    
    @Value("${ratelimiter.geographic.enabled:false}")
    private boolean geographicRateLimitingEnabled;
    
    @Value("${ratelimiter.adaptive.enabled:true}")
    private boolean adaptiveRateLimitingEnabled;

    public RateLimitController(RateLimiterService rateLimiterService,
                              CompositeRateLimiterService compositeRateLimiterService,
                              @org.springframework.beans.factory.annotation.Autowired(required = false) GeographicRateLimitService geographicRateLimitService,
                              ApiKeyService apiKeyService,
                              IpSecurityService ipSecurityService,
                              IpAddressExtractor ipAddressExtractor,
                              AdaptiveRateLimitEngine adaptiveEngine) {
        this.rateLimiterService = rateLimiterService;
        this.compositeRateLimiterService = compositeRateLimiterService;
        this.geographicRateLimitService = geographicRateLimitService;
        this.apiKeyService = apiKeyService;
        this.ipSecurityService = ipSecurityService;
        this.ipAddressExtractor = ipAddressExtractor;
        this.adaptiveEngine = adaptiveEngine;
    }

    @PostMapping("/check")
    @Operation(summary = "Check rate limit for a key",
               description = "Checks if a request is allowed based on the configured rate limits for the given key. Supports geographic rate limiting when enabled.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", 
                    description = "Request allowed",
                    content = @Content(mediaType = "application/json",
                                     schema = @Schema(implementation = RateLimitResponse.class),
                                     examples = @ExampleObject("{\"key\":\"user:123\",\"tokensRequested\":1,\"allowed\":true}"))),
        @ApiResponse(responseCode = "429", 
                    description = "Rate limit exceeded",
                    content = @Content(mediaType = "application/json",
                                     schema = @Schema(implementation = RateLimitResponse.class),
                                     examples = @ExampleObject("{\"key\":\"user:123\",\"tokensRequested\":1,\"allowed\":false}"))),
        @ApiResponse(responseCode = "401", 
                    description = "Invalid API key",
                    content = @Content(mediaType = "application/json",
                                     schema = @Schema(implementation = RateLimitResponse.class))),
        @ApiResponse(responseCode = "403", 
                    description = "IP address not allowed",
                    content = @Content(mediaType = "application/json",
                                     schema = @Schema(implementation = RateLimitResponse.class)))
    })
    public ResponseEntity<RateLimitResponse> checkRateLimit(
            @Parameter(description = "Rate limit request containing key, tokens, optional API key, and optional client info for geographic rate limiting",
                      required = true,
                      content = @Content(examples = @ExampleObject("{\"key\":\"user:123\",\"tokens\":1,\"apiKey\":\"your-api-key\",\"clientInfo\":{\"sourceIP\":\"192.168.1.1\",\"countryCode\":\"US\"}}")))
            @Valid @RequestBody RateLimitRequest request,
            HttpServletRequest httpRequest) {
        
        // Extract client IP address
        String clientIp = ipAddressExtractor.getClientIpAddress(httpRequest);
        
        // Check IP whitelist/blacklist
        if (!ipSecurityService.isIpAllowed(clientIp)) {
            RateLimitResponse response = new RateLimitResponse(request.getKey(), request.getTokens(), false);
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(response);
        }
        
        // Managed credentials bind the tenant and key budgets on the server.
        if (request.getApiKey() != null && request.getApiKey().startsWith("lm_")) {
            var key = credentials == null ? null : credentials.authenticate(request.getApiKey());
            if (key == null) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(new RateLimitResponse(request.getKey(), request.getTokens(), false));
            }
            httpRequest.setAttribute("limitmesh.credential", key.id());
            var tier = key.tier();
            var policy = new CompositeRateLimitConfig(java.util.List.of(
                new LimitDefinition("tenant", RateLimitAlgorithm.TOKEN_BUCKET, "TENANT", tier.capacity, tier.rate, 1, 0, null),
                new LimitDefinition("credential", RateLimitAlgorithm.TOKEN_BUCKET, "USER", key.capacity(), key.refillRate(), 1, 0, null)
            ), CombinationLogic.ALL_MUST_PASS);
            var result = compositeRateLimiterService.checkCompositeRateLimit(
                "managed:" + key.tenant() + ":" + key.id(), request.getTokens(), policy);
            return ResponseEntity.status(result.isAllowed() ? HttpStatus.OK : HttpStatus.TOO_MANY_REQUESTS)
                .body(new RateLimitResponse(request.getKey(), request.getTokens(), result.isAllowed()));
        }

        // Validate API key if provided or required
        if (!apiKeyService.isValidApiKey(request.getApiKey())) {
            RateLimitResponse response = new RateLimitResponse(request.getKey(), request.getTokens(), false);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(response);
        }
        
        // Create IP-based rate limiting key
        String effectiveKey = ipSecurityService.createIpBasedKey(request.getKey(), clientIp);
        
        // Extract headers for geographic detection
        Map<String, String> headers = extractGeographicHeaders(httpRequest);
        
        // Try geographic rate limiting first if enabled and service is available
        if (geographicRateLimitingEnabled && geographicRateLimitService != null
                && request.getAlgorithm() != RateLimitAlgorithm.COMPOSITE && request.getCompositeConfig() == null) {
            try {
                GeographicRateLimitResponse geoResponse = geographicRateLimitService.checkIfApplicable(
                    request, clientIp, headers
                );
                
                // Return geographic response if geographic rules were applied
                if (geoResponse != null && geoResponse.getGeoLocation() != null &&
                    !"NO_GEOGRAPHIC_RULES_APPLY".equals(geoResponse.getFallbackReason())) {
                    
                    // Record traffic event for adaptive learning
                    if (adaptiveRateLimitingEnabled) {
                        adaptiveEngine.recordTrafficEvent(effectiveKey, request.getTokens(), geoResponse.isAllowed());
                    }
                    
                    if (geoResponse.isAllowed()) {
                        return ResponseEntity.ok(geoResponse);
                    } else {
                        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(geoResponse);
                    }
                }
                // If no geographic rules apply, fall through to standard processing
            } catch (org.springframework.dao.DataAccessException unavailable) {
                throw unavailable;
            } catch (Exception e) {
                // Log error but continue with standard rate limiting
                if (logger.isWarnEnabled()) {
                    logger.warn("Geographic rate limiting failed for key: {}, falling back to standard rate limiting",
                              request.getKey(), e);
                }
            }
        }
        
        // Check if this is a composite rate limiting request
        if (request.getAlgorithm() == RateLimitAlgorithm.COMPOSITE || request.getCompositeConfig() != null) {
            // Handle composite rate limiting
            CompositeRateLimitResponse compositeResponse = compositeRateLimiterService.checkCompositeRateLimit(
                effectiveKey, request.getTokens(), request.getCompositeConfig()
            );
            
            // Record traffic event for adaptive learning
            if (adaptiveRateLimitingEnabled) {
                adaptiveEngine.recordTrafficEvent(effectiveKey, request.getTokens(), compositeResponse.isAllowed());
            }
            
            if (compositeResponse.isAllowed()) {
                return ResponseEntity.ok(compositeResponse);
            } else {
                return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(compositeResponse);
            }
        } else {
            // Standard single-algorithm rate limiting
            var decision = rateLimiterService.decide(effectiveKey, request.getKey(), request.getTokens());
            boolean allowed = decision.allowed();
            
            // Record traffic event for adaptive learning
            if (adaptiveRateLimitingEnabled) {
                adaptiveEngine.recordTrafficEvent(effectiveKey, request.getTokens(), allowed);
            }
            
            // Build adaptive info if enabled
            AdaptiveInfo adaptiveInfo = null;
            if (adaptiveRateLimitingEnabled) {
                adaptiveInfo = buildAdaptiveInfo(effectiveKey);
            }
            
            RateLimitResponse response = new RateLimitResponse(request.getKey(), request.getTokens(), allowed, adaptiveInfo);
            
            var result = ResponseEntity.status(allowed ? HttpStatus.OK : HttpStatus.TOO_MANY_REQUESTS)
                .header("RateLimit-Limit", Integer.toString(decision.limit()))
                .header("RateLimit-Remaining", Integer.toString(decision.remaining()))
                .header("RateLimit-Reset", Long.toString((decision.resetMs() + 999) / 1000));
            if (!allowed && request.getTokens() <= decision.limit()) {
                result.header("Retry-After", Long.toString(Math.max(1, (decision.retryMs() + 999) / 1000)));
            }
            return result.body(response);
        }
    }
    
    /**
     * Extract geographic headers from HTTP request for location detection.
     */
    private Map<String, String> extractGeographicHeaders(HttpServletRequest request) {
        Map<String, String> headers = new HashMap<>();
        
        // CloudFlare headers
        addHeaderIfPresent(headers, request, "CF-IPCountry");
        addHeaderIfPresent(headers, request, "CF-IPContinent");
        addHeaderIfPresent(headers, request, "CF-IPCity");
        addHeaderIfPresent(headers, request, "CF-Timezone");
        
        // AWS CloudFront headers
        addHeaderIfPresent(headers, request, "CloudFront-Viewer-Country");
        addHeaderIfPresent(headers, request, "CloudFront-Viewer-Country-Region");
        
        // Azure CDN headers
        addHeaderIfPresent(headers, request, "X-MS-Country-Code");
        addHeaderIfPresent(headers, request, "X-Country-Code");
        
        // Generic geographic headers
        addHeaderIfPresent(headers, request, "X-Country");
        addHeaderIfPresent(headers, request, "X-Region");
        addHeaderIfPresent(headers, request, "X-City");
        addHeaderIfPresent(headers, request, "X-Timezone");
        addHeaderIfPresent(headers, request, "X-GeoIP-Country");
        
        return headers;
    }
    
    /**
     * Build adaptive info for the response if adaptive rate limiting is enabled
     */
    private AdaptiveInfo buildAdaptiveInfo(String key) {
        try {
            AdaptiveRateLimitEngine.AdaptedLimits adaptedLimits = adaptiveEngine.effectiveLimits(key);
            
            if (adaptedLimits != null) {
                AdaptiveInfo.OriginalLimits originalLimits = new AdaptiveInfo.OriginalLimits(
                    adaptedLimits.originalCapacity,
                    adaptedLimits.originalRefillRate
                );
                
                AdaptiveInfo.CurrentLimits currentLimits = new AdaptiveInfo.CurrentLimits(
                    adaptedLimits.adaptedCapacity,
                    adaptedLimits.adaptedRefillRate
                );
                
                String reasoning = adaptedLimits.reasoning.getOrDefault("decision", "Adaptive adjustment applied");
                String nextEvaluation = "PT5M"; // 5 minutes default
                
                return new AdaptiveInfo(
                    originalLimits,
                    currentLimits,
                    reasoning,
                    adaptedLimits.timestamp,
                    nextEvaluation
                );
            }
        } catch (Exception e) {
            logger.debug("Could not build adaptive info for key: {}", key, e);
        }
        return null;
    }
    
    /**
     * Add header to map if present in request.
     */
    private void addHeaderIfPresent(Map<String, String> headers, HttpServletRequest request, String headerName) {
        String headerValue = request.getHeader(headerName);
        if (headerValue != null && !headerValue.trim().isEmpty()) {
            headers.put(headerName, headerValue.trim());
        }
    }
}
