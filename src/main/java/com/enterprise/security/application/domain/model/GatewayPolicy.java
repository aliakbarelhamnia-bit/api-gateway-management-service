package com.enterprise.security.application.domain.model;

import lombok.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * GatewayPolicy — security and traffic policy applied to gateway routes.
 *
 * Policies are reusable — one policy can be attached to many routes.
 * Multiple policies on one route are evaluated in priority order.
 *
 * Policy types and their primary config fields:
 *
 *   JWT_VALIDATION:
 *     jwtIssuer, jwtAudience, jwtRequiredClaims, requiredRoles, requiredScopes
 *
 *   OAUTH2_SCOPE:
 *     requiredScopes
 *
 *   RATE_LIMIT:
 *     rateLimit, rateLimitUnit (SECOND|MINUTE|HOUR), rateLimitKey (TENANT|IP|USER)
 *     burstCapacity (token bucket burst)
 *
 *   CIRCUIT_BREAKER:
 *     failureRateThreshold, slowCallRateThreshold, slowCallDurationMs
 *     waitDurationInOpenState, permittedCallsInHalfOpen
 *
 *   IP_ALLOWLIST / IP_BLOCKLIST:
 *     ipList (CIDR notation: 10.0.0.0/8, 192.168.1.0/24)
 *
 *   API_KEY:
 *     apiKeyHeader (X-API-Key), apiKeySource (HEADER|QUERY_PARAM|COOKIE)
 *
 *   CORS:
 *     corsAllowedOrigins, corsAllowedMethods, corsAllowedHeaders
 *     corsAllowCredentials, corsMaxAge
 *
 *   CACHE:
 *     cacheTtlSeconds, cacheVaryHeaders, cacheByTenant
 *
 *   REQUEST_TRANSFORM / RESPONSE_TRANSFORM:
 *     config map with transform rules
 *
 *   LOGGING / METRICS / TRACING:
 *     config map with observability settings
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GatewayPolicy {

    private String   id;
    private String   tenantId;
    private String   name;
    private String   description;
    private PolicyType type;
    private PolicyScope scope;          // GLOBAL | ROUTE | TENANT | USER
    private Integer  priority;          // evaluation order (lower = first)

    // ── Target ────────────────────────────────────────────────────
    private List<String> routeIds;      // which routes; empty = global
    private List<String> pathPatterns;  // apply by path pattern

    // ── Rate limit ────────────────────────────────────────────────
    private Long    rateLimit;          // max requests in window
    private String  rateLimitUnit;      // SECOND | MINUTE | HOUR | DAY
    private String  rateLimitKey;       // TENANT | IP | USER | API_KEY | GLOBAL
    private Long    burstCapacity;      // allow burst above limit

    // ── Circuit breaker ───────────────────────────────────────────
    private Integer failureRateThreshold;       // % to open CB (default 50)
    private Integer slowCallRateThreshold;      // % slow calls to open (default 100)
    private Long    slowCallDurationMs;         // threshold for "slow" (default 60000)
    private Integer waitDurationInOpenState;    // seconds before half-open
    private Integer permittedCallsInHalfOpen;   // test calls in half-open
    private Integer minimumNumberOfCalls;       // minimum before CB evaluates

    // ── JWT/Auth ──────────────────────────────────────────────────
    private String  jwtIssuer;
    private String  jwtAudience;
    private List<String> jwtRequiredClaims;
    private List<String> requiredRoles;
    private List<String> requiredScopes;

    // ── IP filtering ──────────────────────────────────────────────
    private List<String> ipList;         // CIDR list for allow/block
    private String  ipListType;          // ALLOWLIST | BLOCKLIST

    // ── API Key ───────────────────────────────────────────────────
    private String  apiKeyHeader;        // default: X-API-Key
    private String  apiKeySource;        // HEADER | QUERY_PARAM | COOKIE
    private String  apiKeyQueryParam;    // if source=QUERY_PARAM

    // ── CORS ──────────────────────────────────────────────────────
    private List<String> corsAllowedOrigins;
    private List<String> corsAllowedMethods;
    private List<String> corsAllowedHeaders;
    private Boolean corsAllowCredentials;
    private Long    corsMaxAge;          // seconds

    // ── Cache ─────────────────────────────────────────────────────
    private Long    cacheTtlSeconds;
    private List<String> cacheVaryHeaders;
    private Boolean cacheByTenant;
    private Boolean cachePrivate;

    // ── Generic config (policy-specific additional settings) ──────
    private Map<String, Object> config;

    // ── Status ────────────────────────────────────────────────────
    private Boolean active;
    private Integer version;

    private String  createdBy;
    private Instant createdAt;
    private Instant updatedAt;

    // ─────────────────────────────────────────────────────────────

    public enum PolicyType {
        JWT_VALIDATION,
        OAUTH2_SCOPE,
        RATE_LIMIT,
        CIRCUIT_BREAKER,
        RETRY,
        TIMEOUT,
        BULKHEAD,
        IP_ALLOWLIST,
        IP_BLOCKLIST,
        API_KEY,
        CORS,
        CACHE,
        REQUEST_TRANSFORM,
        RESPONSE_TRANSFORM,
        LOGGING,
        METRICS,
        TRACING
    }

    public enum PolicyScope {
        GLOBAL,   // applies to all routes for this tenant
        ROUTE,    // applies to specific routes
        TENANT,   // tenant-wide override
        USER      // per-user policy
    }

    public static GatewayPolicy create(String tenantId, String name, PolicyType type,
                                        PolicyScope scope, String createdBy) {
        Instant now = Instant.now();
        return GatewayPolicy.builder()
                .id(UUID.randomUUID().toString())
                .tenantId(tenantId).name(name).type(type)
                .scope(scope != null ? scope : PolicyScope.ROUTE)
                .priority(50).active(true).version(1)
                .routeIds(new ArrayList<>())
                .pathPatterns(new ArrayList<>())
                .requiredRoles(new ArrayList<>())
                .requiredScopes(new ArrayList<>())
                .ipList(new ArrayList<>())
                .corsAllowedOrigins(new ArrayList<>())
                .corsAllowedMethods(new ArrayList<>())
                .corsAllowedHeaders(new ArrayList<>())
                .config(new HashMap<>())
                .createdBy(createdBy).createdAt(now).updatedAt(now)
                .build();
    }

    public void bumpVersion() {
        this.version = (version != null ? version : 0) + 1;
        this.updatedAt = Instant.now();
    }

    public boolean isRateLimitPolicy()      { return type == PolicyType.RATE_LIMIT; }
    public boolean isCircuitBreakerPolicy() { return type == PolicyType.CIRCUIT_BREAKER; }
    public boolean isAuthPolicy()           { return type == PolicyType.JWT_VALIDATION || type == PolicyType.OAUTH2_SCOPE; }
    public boolean isIpFilterPolicy()       { return type == PolicyType.IP_ALLOWLIST || type == PolicyType.IP_BLOCKLIST; }
}
