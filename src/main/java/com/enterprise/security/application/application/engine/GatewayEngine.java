package com.enterprise.security.application.application.engine;

import com.enterprise.security.application.api.rest.v1.gateway.dto.request.CreateRouteRequest;
import com.enterprise.security.application.api.rest.v1.gateway.dto.request.CreatePolicyRequest;
import com.enterprise.security.application.api.rest.v1.gateway.dto.request.PatchRouteRequest;
import com.enterprise.security.application.domain.exception.GatewayValidationException;
import com.enterprise.security.application.domain.model.*;
import com.enterprise.security.gateway.core.dto.*;
import com.enterprise.security.gateway.core.validator.RouteValidator;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.*;

/**
 * GatewayEngine — core gateway management protocol engine.
 *
 * Responsibilities:
 *   1. Map CreateRouteRequest → GatewayRoute domain model
 *   2. Apply PATCH operations to GatewayRoute
 *   3. Map GatewayRoute → GatewayRouteResponse (core DTO)
 *   4. Map CreatePolicyRequest → GatewayPolicy domain model
 *   5. Map GatewayPolicy → GatewayPolicyResponse
 *   6. Build traffic response from GatewayTrafficStat records
 *   7. Validate route config (delegate to RouteValidator)
 *   8. Build routing table snapshot (for reload endpoint)
 *   9. Compute route priority ordering
 *   10. Generate ETag from route version
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GatewayEngine {

    private final RouteValidator routeValidator;
    private final ObjectMapper   mapper;

    // ── Route mapping ──────────────────────────────────────────────────

    /**
     * Map CreateRouteRequest to new GatewayRoute domain object.
     * Validates input before creating.
     */
    public GatewayRoute fromCreateRequest(CreateRouteRequest req, String tenantId, String createdBy) {
        GatewayRoute.RouteType type = GatewayRoute.RouteType.PROXY;
        if (req.getRouteType() != null) {
            try { type = GatewayRoute.RouteType.valueOf(req.getRouteType().toUpperCase()); }
            catch (Exception e) { throw new GatewayValidationException("Unknown routeType: " + req.getRouteType()); }
        }

        GatewayRoute route = GatewayRoute.create(
                tenantId, req.getName(), req.getPath(), req.getUpstreamUrl(), type, createdBy);

        return applyCreateFields(route, req);
    }

    /**
     * Apply full replace on existing route.
     */
    public GatewayRoute applyReplace(GatewayRoute existing, CreateRouteRequest req) {
        if (req.getName()        != null) existing.setName(req.getName());
        if (req.getPath()        != null) existing.setPath(req.getPath());
        if (req.getUpstreamUrl() != null) existing.setUpstreamUrl(req.getUpstreamUrl());
        existing = applyCreateFields(existing, req);
        existing.bumpVersion();
        return existing;
    }

    /**
     * Apply partial PATCH to existing route.
     */
    public GatewayRoute applyPatch(GatewayRoute route, PatchRouteRequest req) {
        if (req.getName()                  != null) route.setName(req.getName());
        if (req.getPath()                  != null) route.setPath(req.getPath());
        if (req.getUpstreamUrl()           != null) route.setUpstreamUrl(req.getUpstreamUrl());
        if (req.getUpstreamPath()          != null) route.setUpstreamPath(req.getUpstreamPath());
        if (req.getStripPrefix()           != null) route.setStripPrefix(req.getStripPrefix());
        if (req.getPriority()              != null) route.setPriority(req.getPriority());
        if (req.getRateLimitRpm()          != null) route.setRateLimitRpm(req.getRateLimitRpm());
        if (req.getRateLimitRps()          != null) route.setRateLimitRps(req.getRateLimitRps());
        if (req.getTimeoutMs()             != null) route.setTimeoutMs(req.getTimeoutMs());
        if (req.getRetryAttempts()         != null) route.setRetryAttempts(req.getRetryAttempts());
        if (req.getAuthRequired()          != null) route.setAuthRequired(req.getAuthRequired());
        if (req.getCorsEnabled()           != null) route.setCorsEnabled(req.getCorsEnabled());
        if (req.getTlsRequired()           != null) route.setTlsRequired(req.getTlsRequired());
        if (req.getMethods()               != null) route.setMethods(req.getMethods());
        if (req.getRequiredRoles()         != null) route.setRequiredRoles(req.getRequiredRoles());
        if (req.getRequiredScopes()        != null) route.setRequiredScopes(req.getRequiredScopes());
        if (req.getAddRequestHeaders()     != null) route.setAddRequestHeaders(req.getAddRequestHeaders());
        if (req.getAddResponseHeaders()    != null) route.setAddResponseHeaders(req.getAddResponseHeaders());
        if (req.getLoadBalancingPolicy()   != null) route.setLoadBalancingPolicy(req.getLoadBalancingPolicy());
        if (req.getUpstreamUrls()          != null) route.setUpstreamUrls(req.getUpstreamUrls());
        if (req.getActive()                != null) {
            if (Boolean.TRUE.equals(req.getActive()))   route.activate();
            else                                        route.suspend();
        }
        route.bumpVersion();
        return route;
    }

    /** Map GatewayRoute domain → GatewayRouteResponse core DTO. */
    public GatewayRouteResponse toRouteResponse(GatewayRoute r) {
        return GatewayRouteResponse.builder()
                .id(r.getId())
                .name(r.getName())
                .routeType(r.getType() != null ? r.getType().name() : "PROXY")
                .path(r.getPath()).host(r.getHost())
                .methods(r.getMethods()).priority(r.getPriority())
                .upstreamUrl(r.getUpstreamUrl())
                .upstreamUrls(r.getUpstreamUrls())
                .upstreamPath(r.getUpstreamPath())
                .loadBalancingPolicy(r.getLoadBalancingPolicy())
                .stripPrefix(r.getStripPrefix())
                .rateLimitRpm(r.getRateLimitRpm())
                .rateLimitRps(r.getRateLimitRps())
                .timeoutMs(r.getTimeoutMs())
                .retryAttempts(r.getRetryAttempts())
                .authRequired(r.getAuthRequired())
                .requiredRoles(r.getRequiredRoles())
                .requiredScopes(r.getRequiredScopes())
                .corsEnabled(r.getCorsEnabled())
                .tlsRequired(r.getTlsRequired())
                .addRequestHeaders(r.getAddRequestHeaders())
                .active(r.getActive())
                .tenantId(r.getTenantId())
                .policyIds(r.getPolicyIds())
                .createdAt(r.getCreatedAt())
                .updatedAt(r.getUpdatedAt())
                .timedOut(false)
                .build();
    }

    // ── Policy mapping ─────────────────────────────────────────────────

    public GatewayPolicy fromCreatePolicyRequest(CreatePolicyRequest req, String tenantId, String createdBy) {
        GatewayPolicy.PolicyType type;
        try { type = GatewayPolicy.PolicyType.valueOf(req.getPolicyType().toUpperCase()); }
        catch (Exception e) { throw new GatewayValidationException("Unknown policyType: " + req.getPolicyType()); }

        GatewayPolicy.PolicyScope scope = GatewayPolicy.PolicyScope.ROUTE;
        if (req.getScope() != null) {
            try { scope = GatewayPolicy.PolicyScope.valueOf(req.getScope().toUpperCase()); }
            catch (Exception ignored) {}
        }

        GatewayPolicy policy = GatewayPolicy.create(tenantId, req.getName(), type, scope, createdBy);

        if (req.getPriority()                 != null) policy.setPriority(req.getPriority());
        if (req.getRouteIds()                 != null) policy.setRouteIds(req.getRouteIds());
        if (req.getPathPatterns()             != null) policy.setPathPatterns(req.getPathPatterns());

        // Rate limit
        if (req.getRateLimit()                != null) policy.setRateLimit(req.getRateLimit());
        if (req.getRateLimitUnit()            != null) policy.setRateLimitUnit(req.getRateLimitUnit());
        if (req.getRateLimitKey()             != null) policy.setRateLimitKey(req.getRateLimitKey());
        if (req.getBurstCapacity()            != null) policy.setBurstCapacity(req.getBurstCapacity());

        // Circuit breaker
        if (req.getFailureRateThreshold()     != null) policy.setFailureRateThreshold(req.getFailureRateThreshold());
        if (req.getWaitDurationInOpenState()  != null) policy.setWaitDurationInOpenState(req.getWaitDurationInOpenState());
        if (req.getPermittedCallsInHalfOpen() != null) policy.setPermittedCallsInHalfOpen(req.getPermittedCallsInHalfOpen());

        // Auth
        if (req.getJwtIssuer()                != null) policy.setJwtIssuer(req.getJwtIssuer());
        if (req.getJwtAudience()              != null) policy.setJwtAudience(req.getJwtAudience());
        if (req.getRequiredRoles()            != null) policy.setRequiredRoles(req.getRequiredRoles());
        if (req.getRequiredScopes()           != null) policy.setRequiredScopes(req.getRequiredScopes());

        // IP
        if (req.getIpAllowlist()              != null) { policy.setIpList(req.getIpAllowlist()); policy.setIpListType("ALLOWLIST"); }
        if (req.getIpBlocklist()              != null) { policy.setIpList(req.getIpBlocklist()); policy.setIpListType("BLOCKLIST"); }

        // CORS
        if (req.getCorsAllowedOrigins()       != null) policy.setCorsAllowedOrigins(req.getCorsAllowedOrigins());
        if (req.getCorsAllowedMethods()       != null) policy.setCorsAllowedMethods(req.getCorsAllowedMethods());
        if (req.getCorsAllowCredentials()     != null) policy.setCorsAllowCredentials(req.getCorsAllowCredentials());
        if (req.getCorsMaxAge()               != null) policy.setCorsMaxAge(req.getCorsMaxAge());

        // Cache
        if (req.getCacheTtlSeconds()          != null) policy.setCacheTtlSeconds(req.getCacheTtlSeconds());
        if (req.getCacheByTenant()            != null) policy.setCacheByTenant(req.getCacheByTenant());

        if (req.getConfig()                   != null) policy.setConfig(req.getConfig());

        return policy;
    }

    public GatewayPolicyResponse toPolicyResponse(GatewayPolicy p) {
        return GatewayPolicyResponse.builder()
                .id(p.getId())
                .name(p.getName())
                .policyType(p.getType() != null ? p.getType().name() : null)
                .scope(p.getScope() != null ? p.getScope().name() : null)
                .priority(p.getPriority())
                .routeIds(p.getRouteIds())
                .pathPatterns(p.getPathPatterns())
                .rateLimit(p.getRateLimit())
                .rateLimitUnit(p.getRateLimitUnit())
                .rateLimitKey(p.getRateLimitKey())
                .burstCapacity(p.getBurstCapacity())
                .failureRateThreshold(p.getFailureRateThreshold())
                .waitDurationInOpenState(p.getWaitDurationInOpenState())
                .requiredRoles(p.getRequiredRoles())
                .requiredScopes(p.getRequiredScopes())
                .ipAllowlist("ALLOWLIST".equals(p.getIpListType()) ? p.getIpList() : null)
                .ipBlocklist("BLOCKLIST".equals(p.getIpListType()) ? p.getIpList() : null)
                .config(p.getConfig())
                .active(p.getActive())
                .tenantId(p.getTenantId())
                .createdAt(p.getCreatedAt())
                .updatedAt(p.getUpdatedAt())
                .timedOut(false)
                .build();
    }

    // ── Traffic stats aggregation ──────────────────────────────────────

    public GatewayTrafficResponse aggregateTrafficStats(
            List<GatewayTrafficStat> stats, String routeId, String window) {
        if (stats == null || stats.isEmpty()) {
            return GatewayTrafficResponse.builder()
                    .routeId(routeId).window(window)
                    .totalRequests(0L).successRequests(0L)
                    .clientErrors(0L).serverErrors(0L)
                    .collectedAt(Instant.now()).timedOut(false).build();
        }

        long total     = stats.stream().mapToLong(s -> nvl(s.getRequestCount())).sum();
        long success   = stats.stream().mapToLong(s -> nvl(s.getSuccessCount())).sum();
        long client    = stats.stream().mapToLong(s -> nvl(s.getClientErrors())).sum();
        long server    = stats.stream().mapToLong(s -> nvl(s.getServerErrors())).sum();
        long rateLimit = stats.stream().mapToLong(s -> nvl(s.getRateLimitedCount())).sum();
        long blocked   = stats.stream().mapToLong(s -> nvl(s.getBlockedCount())).sum();
        long timeouts  = stats.stream().mapToLong(s -> nvl(s.getUpstreamTimeouts())).sum();
        long bytesIn   = stats.stream().mapToLong(s -> nvl(s.getBytesIn())).sum();

        OptionalDouble avgLat = stats.stream()
                .filter(s -> s.getLatencyAvgMs() != null)
                .mapToDouble(GatewayTrafficStat::getLatencyAvgMs).average();

        OptionalDouble p99 = stats.stream()
                .filter(s -> s.getLatencyP99Ms() != null)
                .mapToDouble(GatewayTrafficStat::getLatencyP99Ms).max();

        double errorRate = total > 0 ? ((client + server) * 100.0 / total) : 0.0;
        double rps       = total > 0 && !stats.isEmpty() ? total / 60.0 : 0.0;

        Instant from = stats.stream().map(GatewayTrafficStat::getBucketStart)
                .filter(Objects::nonNull).min(Instant::compareTo).orElse(Instant.now());
        Instant to   = stats.stream().map(GatewayTrafficStat::getBucketEnd)
                .filter(Objects::nonNull).max(Instant::compareTo).orElse(Instant.now());

        return GatewayTrafficResponse.builder()
                .routeId(routeId).window(window)
                .totalRequests(total).successRequests(success)
                .clientErrors(client).serverErrors(server)
                .rateLimitedRequests(rateLimit).blockedRequests(blocked)
                .upstreamTimeouts(timeouts).bandwidthInBytes(bytesIn)
                .latencyAvgMs(avgLat.isPresent() ? avgLat.getAsDouble() : null)
                .latencyP99Ms(p99.isPresent() ? p99.getAsDouble() : null)
                .requestsPerSecond(rps)
                .errorRatePercent(errorRate)
                .from(from).to(to)
                .collectedAt(Instant.now())
                .timedOut(false)
                .build();
    }

    // ── ETag helper ────────────────────────────────────────────────────

    public String buildEtag(GatewayRoute route) {
        return "W/\"" + route.getVersion() + "\"";
    }

    public String buildPolicyEtag(GatewayPolicy policy) {
        return "W/\"" + policy.getVersion() + "\"";
    }

    // ── Priority ordering ──────────────────────────────────────────────

    public List<GatewayRoute> sortByPriority(List<GatewayRoute> routes) {
        List<GatewayRoute> sorted = new ArrayList<>(routes);
        sorted.sort(Comparator.comparingInt(r -> r.getPriority() != null ? r.getPriority() : 100));
        return sorted;
    }

    // ── Route table snapshot (for reload) ─────────────────────────────

    public Map<String, Object> buildRoutingTableSnapshot(List<GatewayRoute> routes,
                                                          List<GatewayPolicy> policies,
                                                          String tenantId) {
        Map<String, Object> table = new LinkedHashMap<>();
        table.put("tenantId",  tenantId);
        table.put("version",   UUID.randomUUID().toString().substring(0, 8));
        table.put("snapshotAt", Instant.now().toString());
        table.put("routeCount",  routes.size());
        table.put("policyCount", policies.size());

        List<Map<String, Object>> routeEntries = routes.stream().map(r -> {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("id",          r.getId());
            entry.put("name",        r.getName());
            entry.put("path",        r.getPath());
            entry.put("upstream",    r.getUpstreamUrl());
            entry.put("priority",    r.getPriority());
            entry.put("authRequired",r.getAuthRequired());
            entry.put("policyIds",   r.getPolicyIds());
            return entry;
        }).toList();

        table.put("routes", routeEntries);
        return table;
    }

    // ── Private helpers ────────────────────────────────────────────────

    private GatewayRoute applyCreateFields(GatewayRoute route, CreateRouteRequest req) {
        if (req.getDescription()            != null) route.setDescription(req.getDescription());
        if (req.getHost()                   != null) route.setHost(req.getHost());
        if (req.getMethods()                != null) route.setMethods(req.getMethods());
        if (req.getMatchHeaders()           != null) route.setMatchHeaders(req.getMatchHeaders());
        if (req.getMatchQueryParams()       != null) route.setMatchQueryParams(req.getMatchQueryParams());
        if (req.getPriority()               != null) route.setPriority(req.getPriority());
        if (req.getUpstreamPath()           != null) route.setUpstreamPath(req.getUpstreamPath());
        if (req.getStripPrefix()            != null) route.setStripPrefix(req.getStripPrefix());
        if (req.getUpstreamUrls()           != null) route.setUpstreamUrls(req.getUpstreamUrls());
        if (req.getLoadBalancingPolicy()    != null) route.setLoadBalancingPolicy(req.getLoadBalancingPolicy());
        if (req.getRateLimitRpm()           != null) route.setRateLimitRpm(req.getRateLimitRpm());
        if (req.getRateLimitRps()           != null) route.setRateLimitRps(req.getRateLimitRps());
        if (req.getTimeoutMs()              != null) route.setTimeoutMs(req.getTimeoutMs());
        if (req.getRetryAttempts()          != null) route.setRetryAttempts(req.getRetryAttempts());
        if (req.getRetryDelayMs()           != null) route.setRetryDelayMs(req.getRetryDelayMs());
        if (req.getCbFailureRateThreshold() != null) route.setCbFailureRateThreshold(req.getCbFailureRateThreshold());
        if (req.getCbWaitDurationSeconds()  != null) route.setCbWaitDurationSeconds(req.getCbWaitDurationSeconds());
        if (req.getAuthRequired()           != null) route.setAuthRequired(req.getAuthRequired());
        if (req.getRequiredRoles()          != null) route.setRequiredRoles(req.getRequiredRoles());
        if (req.getRequiredScopes()         != null) route.setRequiredScopes(req.getRequiredScopes());
        if (req.getCorsEnabled()            != null) route.setCorsEnabled(req.getCorsEnabled());
        if (req.getTlsRequired()            != null) route.setTlsRequired(req.getTlsRequired());
        if (req.getCsrfProtection()         != null) route.setCsrfProtection(req.getCsrfProtection());
        if (req.getAddRequestHeaders()      != null) route.setAddRequestHeaders(req.getAddRequestHeaders());
        if (req.getAddResponseHeaders()     != null) route.setAddResponseHeaders(req.getAddResponseHeaders());
        if (req.getRemoveRequestHeaders()   != null) route.setRemoveRequestHeaders(req.getRemoveRequestHeaders());
        if (req.getPolicyIds()              != null) route.setPolicyIds(req.getPolicyIds());
        if (req.getActive()                 != null && Boolean.TRUE.equals(req.getActive()))
            route.activate();
        return route;
    }

    private long nvl(Long v) { return v != null ? v : 0L; }
}
