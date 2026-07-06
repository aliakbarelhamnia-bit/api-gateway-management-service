package com.enterprise.security.application.domain.model;

import lombok.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * GatewayRoute — aggregate root for an API Gateway routing rule.
 *
 * Lifecycle:
 *   DRAFT → ACTIVE → SUSPENDED → DEPRECATED
 *
 * A route maps incoming requests to upstream services via:
 *   path predicate     → /api/v1/users/** matches any users path
 *   host predicate     → api.acme.com (virtual hosting)
 *   method filter      → restrict to GET/POST only
 *   header predicates  → X-API-Version=2 required
 *
 * Traffic management per route:
 *   rateLimitRpm       → per-tenant sliding window
 *   timeoutMs          → upstream call timeout
 *   retryAttempts      → automatic retry on 5xx
 *   circuitBreaker     → open on failure threshold
 *
 * Policy attachment:
 *   Routes can have multiple policies attached (JWT, IP list, CORS, etc.)
 *   Policy evaluation order determined by policy.priority.
 *
 * Version:
 *   Every change bumps version → ETag for conditional GETs
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GatewayRoute {

    private String   id;
    private String   tenantId;
    private String   name;
    private String   description;

    // ── Route type ────────────────────────────────────────────────
    private RouteType type;           // PROXY | REDIRECT | AGGREGATE | MOCK

    // ── Matching predicates ───────────────────────────────────────
    private String   path;            // /api/v1/users/** (Ant-style path pattern)
    private String   host;            // api.example.com (optional virtual host)
    private List<String> methods;     // [GET, POST] (null = all methods)
    private Map<String, String> matchHeaders;      // required request headers
    private Map<String, String> matchQueryParams;  // required query params
    private Integer  priority;        // route resolution priority (lower = higher)

    // ── Upstream target ───────────────────────────────────────────
    private String   upstreamUrl;          // http://identity-service:8082
    private String   upstreamPath;         // rewrite: /api/v1/users → /internal/users
    private String   stripPrefix;          // /api/v1 → strip before forwarding
    private List<String> upstreamUrls;     // pool for load balancing
    private String   loadBalancingPolicy;  // ROUND_ROBIN | LEAST_CONN | IP_HASH | RANDOM | WEIGHTED

    // ── Traffic management ────────────────────────────────────────
    private Long    rateLimitRpm;          // requests/minute (null = no limit)
    private Long    rateLimitRps;          // requests/second
    private Long    timeoutMs;             // upstream timeout (default 30000ms)
    private Integer retryAttempts;         // max retries on 5xx (default 0)
    private Long    retryDelayMs;          // delay between retries

    // ── Circuit breaker config ────────────────────────────────────
    private Integer cbFailureRateThreshold;      // % failures to open CB (default 50)
    private Integer cbWaitDurationSeconds;       // seconds in OPEN state
    private Integer cbPermittedCallsHalfOpen;    // calls in HALF_OPEN

    // ── Security ──────────────────────────────────────────────────
    private Boolean authRequired;         // require valid JWT Bearer
    private List<String> requiredRoles;   // RBAC roles
    private List<String> requiredScopes;  // OAuth2 scopes
    private Boolean corsEnabled;
    private Boolean tlsRequired;
    private Boolean csrfProtection;
    private Boolean xssProtection;

    // ── Header transformation ─────────────────────────────────────
    private Map<String, String> addRequestHeaders;    // inject before upstream
    private Map<String, String> addResponseHeaders;   // inject in response
    private List<String> removeRequestHeaders;
    private List<String> removeResponseHeaders;

    // ── Status & versioning ───────────────────────────────────────
    private RouteStatus status;
    private Boolean     active;
    private Integer     version;

    // ── Attached policies ─────────────────────────────────────────
    private List<String> policyIds;   // GatewayPolicy IDs attached to this route

    // ── Stats (denormalized, updated by scheduled job) ────────────
    private Long    requestsTotal;
    private Long    requestsLastHour;
    private Double  errorRatePercent;
    private Long    avgLatencyMs;
    private Instant lastRequestAt;

    // ── Metadata ──────────────────────────────────────────────────
    private String  createdBy;
    private Instant createdAt;
    private Instant updatedAt;
    private Instant publishedAt;

    // ─────────────────────────────────────────────────────────────

    public enum RouteType {
        PROXY,       // forward to upstream
        REDIRECT,    // HTTP redirect
        AGGREGATE,   // merge multiple upstream calls
        MOCK         // return static response (for dev/testing)
    }

    public enum RouteStatus {
        DRAFT,
        ACTIVE,
        SUSPENDED,
        DEPRECATED;

        public boolean isUsable() { return this == ACTIVE; }
    }

    public static GatewayRoute create(String tenantId, String name, String path,
                                       String upstreamUrl, RouteType type, String createdBy) {
        Instant now = Instant.now();
        return GatewayRoute.builder()
                .id(UUID.randomUUID().toString())
                .tenantId(tenantId).name(name).path(path)
                .upstreamUrl(upstreamUrl).type(type != null ? type : RouteType.PROXY)
                .status(RouteStatus.DRAFT)
                .active(false)  // must be explicitly activated
                .priority(100)
                .timeoutMs(30_000L)
                .retryAttempts(0)
                .authRequired(true)  // secure by default
                .corsEnabled(false)
                .tlsRequired(true)
                .csrfProtection(false)
                .version(1)
                .requestsTotal(0L).requestsLastHour(0L).errorRatePercent(0.0)
                .methods(new ArrayList<>())
                .requiredRoles(new ArrayList<>())
                .requiredScopes(new ArrayList<>())
                .upstreamUrls(new ArrayList<>())
                .policyIds(new ArrayList<>())
                .addRequestHeaders(new HashMap<>())
                .addResponseHeaders(new HashMap<>())
                .removeRequestHeaders(new ArrayList<>())
                .matchHeaders(new HashMap<>())
                .matchQueryParams(new HashMap<>())
                .createdBy(createdBy).createdAt(now).updatedAt(now).build();
    }

    public void activate()   { this.status = RouteStatus.ACTIVE;   this.active = true;  this.publishedAt = Instant.now(); this.updatedAt = Instant.now(); }
    public void suspend()    { this.status = RouteStatus.SUSPENDED; this.active = false; this.updatedAt = Instant.now(); }
    public void deprecate()  { this.status = RouteStatus.DEPRECATED; this.active = false; this.updatedAt = Instant.now(); }
    public void bumpVersion(){ this.version = (version != null ? version : 0) + 1; this.updatedAt = Instant.now(); }

    public boolean isActive()      { return status == RouteStatus.ACTIVE && Boolean.TRUE.equals(active); }
    public boolean hasRateLimit()  { return rateLimitRpm != null || rateLimitRps != null; }
    public boolean hasCb()         { return cbFailureRateThreshold != null; }

    public void recordRequest(boolean success, long latencyMs) {
        this.requestsTotal        = (requestsTotal != null ? requestsTotal : 0L) + 1;
        this.requestsLastHour     = (requestsLastHour != null ? requestsLastHour : 0L) + 1;
        this.lastRequestAt        = Instant.now();
        if (!success && requestsTotal != null && requestsTotal > 0) {
            long errors = (long)(errorRatePercent != null ? errorRatePercent * requestsTotal / 100 : 0) + 1;
            this.errorRatePercent = errors * 100.0 / requestsTotal;
        }
        this.avgLatencyMs = avgLatencyMs != null
                ? (avgLatencyMs + latencyMs) / 2
                : latencyMs;
        this.updatedAt = Instant.now();
    }
}
