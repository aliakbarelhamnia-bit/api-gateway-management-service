package com.enterprise.security.application.application.service;

import com.enterprise.security.application.api.rest.v1.gateway.dto.request.*;
import com.enterprise.security.application.api.rest.v1.gateway.dto.response.*;
import com.enterprise.security.application.application.engine.GatewayEngine;
import com.enterprise.security.application.domain.exception.*;
import com.enterprise.security.application.domain.model.*;
import com.enterprise.security.application.domain.port.*;
import com.enterprise.security.application.infrastructure.cache.GatewayCache;
import com.enterprise.security.application.infrastructure.kafka.GatewayEventProducer;
import com.enterprise.security.application.infrastructure.metrics.GatewayMetrics;
import com.enterprise.security.gateway.core.dto.*;
import com.enterprise.security.gateway.core.validator.RouteValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/**
 * GatewayManagementService — 20 APIs (GW-001 to GW-020)
 *
 * Groups:
 *   GW-001 to GW-007  → Route CRUD + activation + duplicate check
 *   GW-008 to GW-012  → Policy CRUD + attach/detach
 *   GW-013 to GW-016  → Traffic (stats, health, reload, ingest)
 *   GW-017 to GW-020  → Internal (mesh initiate, routing table, stats, cleanup)
 *
 * Security design:
 *   - Routes are created in DRAFT status — must be explicitly activated (GW-005)
 *   - authRequired defaults to TRUE — all routes require JWT unless explicitly disabled
 *   - Policies evaluated in priority order — lower priority number = evaluated first
 *   - RATE_LIMIT and CIRCUIT_BREAKER policies use Redis for distributed state
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GatewayManagementService {

    private final GatewayRouteRepository      routeRepo;
    private final GatewayPolicyRepository     policyRepo;
    private final GatewayTrafficStatRepository trafficRepo;
    private final GatewayEngine               engine;
    private final RouteValidator              routeValidator;
    private final GatewayEventProducer        eventProducer;
    private final GatewayCache                cache;
    private final GatewayMetrics              metrics;

    @Value("${gateway.base-url:https://api.enterprise.security}")
    private String baseUrl;

    // ══════════════════════════════════════════════════════════════════
    // ROUTE CRUD — GW-001 to GW-007
    // ══════════════════════════════════════════════════════════════════

    // ══ GW-001: Create Route ══════════════════════════════════════════
    @Transactional
    public GatewayRouteApiResponse createRoute(CreateRouteRequest req, String tenantId) {
        // Uniqueness checks
        if (routeRepo.existsByName(req.getName(), tenantId))
            throw new GatewayRouteConflictException("Route name already exists: " + req.getName());

        // Validate via RouteValidator
        String error = routeValidator.validateSingle(
                com.enterprise.security.gateway.core.dto.GatewayRouteRequest.builder()
                        .name(req.getName()).path(req.getPath()).upstreamUrl(req.getUpstreamUrl())
                        .tenantId(tenantId).operation("CREATE").build(), true);
        if (error != null) throw new GatewayValidationException(error);

        String createdBy = req.getRequestedBy() != null ? req.getRequestedBy() : "system";
        GatewayRoute route = engine.fromCreateRequest(req, tenantId, createdBy);
        GatewayRoute saved = routeRepo.save(route);

        cache.evictRoutes(tenantId);
        eventProducer.publishRouteCreated(saved);
        metrics.recordRouteCreated(tenantId);

        log.info("GW-001: route created id=[{}] name=[{}] path=[{}] tenant=[{}]",
                saved.getId(), saved.getName(), saved.getPath(), tenantId);
        return GatewayRouteApiResponse.from(saved);
    }

    // ══ GW-002: Get Route ═════════════════════════════════════════════
    @Transactional(readOnly = true)
    public GatewayRouteApiResponse getRoute(String id, String tenantId) {
        GatewayRouteApiResponse cached = cache.getRoute(id, tenantId);
        if (cached != null) return cached;

        GatewayRoute route = routeRepo.findById(id, tenantId)
                .orElseThrow(() -> new GatewayRouteNotFoundException(id));
        GatewayRouteApiResponse response = GatewayRouteApiResponse.from(route);
        cache.putRoute(id, response, tenantId);
        return response;
    }

    // ══ GW-003: Replace Route (full update) ════════════════════════════
    @Transactional
    public GatewayRouteApiResponse replaceRoute(String id, CreateRouteRequest req, String tenantId) {
        GatewayRoute existing = routeRepo.findById(id, tenantId)
                .orElseThrow(() -> new GatewayRouteNotFoundException(id));

        // Name uniqueness (if changing)
        if (req.getName() != null && !req.getName().equals(existing.getName())
                && routeRepo.existsByName(req.getName(), tenantId))
            throw new GatewayRouteConflictException("Route name already exists: " + req.getName());

        GatewayRoute updated = engine.applyReplace(existing, req);
        GatewayRoute saved   = routeRepo.save(updated);

        cache.evictRoute(id, tenantId);
        cache.evictRoutes(tenantId);
        eventProducer.publishRouteUpdated(saved);
        metrics.recordRouteUpdated(tenantId);

        log.info("GW-003: route replaced id=[{}] tenant=[{}]", id, tenantId);
        return GatewayRouteApiResponse.from(saved);
    }

    // ══ GW-004: Patch Route (partial update) ═══════════════════════════
    @Transactional
    public GatewayRouteApiResponse patchRoute(String id, PatchRouteRequest req, String tenantId) {
        GatewayRoute existing = routeRepo.findById(id, tenantId)
                .orElseThrow(() -> new GatewayRouteNotFoundException(id));

        GatewayRoute patched = engine.applyPatch(existing, req);
        GatewayRoute saved   = routeRepo.save(patched);

        cache.evictRoute(id, tenantId);
        cache.evictRoutes(tenantId);
        eventProducer.publishRouteUpdated(saved);

        log.info("GW-004: route patched id=[{}] tenant=[{}]", id, tenantId);
        return GatewayRouteApiResponse.from(saved);
    }

    // ══ GW-005: Activate / Deactivate Route ════════════════════════════
    @Transactional
    public GatewayRouteApiResponse setRouteStatus(String id, boolean activate, String tenantId) {
        GatewayRoute route = routeRepo.findById(id, tenantId)
                .orElseThrow(() -> new GatewayRouteNotFoundException(id));

        if (activate) route.activate(); else route.suspend();
        GatewayRoute saved = routeRepo.save(route);

        cache.evictRoute(id, tenantId);
        cache.evictRoutes(tenantId);
        eventProducer.publishRouteStatusChanged(saved, activate ? "ACTIVATED" : "SUSPENDED");

        log.info("GW-005: route {} id=[{}] tenant=[{}]", activate ? "activated" : "suspended", id, tenantId);
        return GatewayRouteApiResponse.from(saved);
    }

    // ══ GW-006: Delete Route ═══════════════════════════════════════════
    @Transactional
    public void deleteRoute(String id, String tenantId) {
        routeRepo.findById(id, tenantId).orElseThrow(() -> new GatewayRouteNotFoundException(id));
        routeRepo.delete(id, tenantId);
        cache.evictRoute(id, tenantId);
        cache.evictRoutes(tenantId);
        eventProducer.publishRouteDeleted(id, tenantId);

        log.info("GW-006: route deleted id=[{}] tenant=[{}]", id, tenantId);
    }

    // ══ GW-007: List Routes ════════════════════════════════════════════
    @Transactional(readOnly = true)
    public List<GatewayRouteApiResponse> listRoutes(String tenantId, String status,
                                                      int page, int size) {
        List<GatewayRoute> routes;
        if (status != null && !status.isBlank()) {
            try {
                GatewayRoute.RouteStatus s = GatewayRoute.RouteStatus.valueOf(status.toUpperCase());
                routes = routeRepo.findByStatus(s, tenantId);
            } catch (Exception e) {
                routes = routeRepo.findAll(tenantId, size, page * size);
            }
        } else {
            routes = routeRepo.findAll(tenantId, size, page * size);
        }

        return engine.sortByPriority(routes).stream()
                .map(GatewayRouteApiResponse::from)
                .collect(Collectors.toList());
    }

    // ══ GW-007 (keyset/seek): List Routes — priority-ordered, constant-cost deep pages ══
    @Transactional(readOnly = true)
    public GatewayRouteCursorResponse listRoutesSeek(String tenantId, String cursor, int size) {
        GatewayRouteRepository.CursorPage p = routeRepo.findAllKeyset(tenantId, cursor, size);
        return GatewayRouteCursorResponse.builder()
                .routes(p.routes().stream().map(GatewayRouteApiResponse::from).collect(Collectors.toList()))
                .nextCursor(p.nextCursor())
                .pageSize(size)
                .build();
    }

    // ══════════════════════════════════════════════════════════════════
    // POLICY CRUD — GW-008 to GW-012
    // ══════════════════════════════════════════════════════════════════

    // ══ GW-008: Create Policy ══════════════════════════════════════════
    @Transactional
    public GatewayPolicyApiResponse createPolicy(CreatePolicyRequest req, String tenantId) {
        if (policyRepo.existsByName(req.getName(), tenantId))
            throw new GatewayRouteConflictException("Policy name already exists: " + req.getName());

        GatewayPolicy policy = engine.fromCreatePolicyRequest(req, tenantId,
                req.getRequestedBy() != null ? req.getRequestedBy() : "system");
        GatewayPolicy saved = policyRepo.save(policy);

        // Attach to routes if specified
        if (req.getRouteIds() != null && !req.getRouteIds().isEmpty()) {
            attachPolicyToRoutes(saved.getId(), req.getRouteIds(), tenantId);
        }

        eventProducer.publishPolicyCreated(saved);
        metrics.recordPolicyCreated(tenantId);
        log.info("GW-008: policy created id=[{}] type=[{}] tenant=[{}]",
                saved.getId(), saved.getType(), tenantId);
        return GatewayPolicyApiResponse.from(saved);
    }

    // ══ GW-009: Get Policy ═════════════════════════════════════════════
    @Transactional(readOnly = true)
    public GatewayPolicyApiResponse getPolicy(String id, String tenantId) {
        return GatewayPolicyApiResponse.from(policyRepo.findById(id, tenantId)
                .orElseThrow(() -> new GatewayPolicyNotFoundException(id)));
    }

    // ══ GW-010: Update Policy ══════════════════════════════════════════
    @Transactional
    public GatewayPolicyApiResponse updatePolicy(String id, CreatePolicyRequest req, String tenantId) {
        GatewayPolicy existing = policyRepo.findById(id, tenantId)
                .orElseThrow(() -> new GatewayPolicyNotFoundException(id));

        // Apply updates
        if (req.getName()                  != null) existing.setName(req.getName());
        if (req.getPriority()              != null) existing.setPriority(req.getPriority());
        if (req.getRateLimit()             != null) existing.setRateLimit(req.getRateLimit());
        if (req.getRateLimitUnit()         != null) existing.setRateLimitUnit(req.getRateLimitUnit());
        if (req.getRateLimitKey()          != null) existing.setRateLimitKey(req.getRateLimitKey());
        if (req.getBurstCapacity()         != null) existing.setBurstCapacity(req.getBurstCapacity());
        if (req.getFailureRateThreshold()  != null) existing.setFailureRateThreshold(req.getFailureRateThreshold());
        if (req.getWaitDurationInOpenState()!=null) existing.setWaitDurationInOpenState(req.getWaitDurationInOpenState());
        if (req.getRequiredRoles()         != null) existing.setRequiredRoles(req.getRequiredRoles());
        if (req.getRequiredScopes()        != null) existing.setRequiredScopes(req.getRequiredScopes());
        if (req.getCorsAllowedOrigins()    != null) existing.setCorsAllowedOrigins(req.getCorsAllowedOrigins());
        if (req.getCacheTtlSeconds()       != null) existing.setCacheTtlSeconds(req.getCacheTtlSeconds());
        if (req.getConfig()                != null) existing.setConfig(req.getConfig());
        if (req.getActive()                != null) existing.setActive(req.getActive());
        existing.bumpVersion();

        GatewayPolicy saved = policyRepo.save(existing);
        log.info("GW-010: policy updated id=[{}] tenant=[{}]", id, tenantId);
        return GatewayPolicyApiResponse.from(saved);
    }

    // ══ GW-011: Delete Policy ══════════════════════════════════════════
    @Transactional
    public void deletePolicy(String id, String tenantId) {
        policyRepo.findById(id, tenantId).orElseThrow(() -> new GatewayPolicyNotFoundException(id));
        policyRepo.delete(id, tenantId);
        log.info("GW-011: policy deleted id=[{}] tenant=[{}]", id, tenantId);
    }

    // ══ GW-012: Attach / Detach Policy to Routes ═══════════════════════
    @Transactional
    public Map<String, Object> attachPolicy(String policyId, AttachPolicyRequest req, String tenantId) {
        GatewayPolicy policy = policyRepo.findById(policyId, tenantId)
                .orElseThrow(() -> new GatewayPolicyNotFoundException(policyId));

        int attached = 0;
        if (req.getRouteIds() != null) {
            attached = attachPolicyToRoutes(policyId, req.getRouteIds(), tenantId);
        }
        policy.setRouteIds(req.getRouteIds());
        policy.bumpVersion();
        policyRepo.save(policy);

        cache.evictRoutes(tenantId);
        log.info("GW-012: policy attached policyId=[{}] routes=[{}] tenant=[{}]",
                policyId, attached, tenantId);
        return Map.of("policyId", policyId, "attachedRoutes", attached,
                "tenantId", tenantId, "attachedAt", Instant.now());
    }

    // ══════════════════════════════════════════════════════════════════
    // TRAFFIC & HEALTH — GW-013 to GW-016
    // ══════════════════════════════════════════════════════════════════

    // ══ GW-013: Get Traffic Stats ══════════════════════════════════════
    @Transactional(readOnly = true)
    public GatewayTrafficResponse getTrafficStats(String routeId, String window, String tenantId) {
        String w = window != null ? window.toUpperCase() : "LAST_HOUR";
        Instant from = switch (w) {
            case "LAST_MINUTE" -> Instant.now().minus(1,  ChronoUnit.MINUTES);
            case "LAST_HOUR"   -> Instant.now().minus(1,  ChronoUnit.HOURS);
            case "LAST_DAY"    -> Instant.now().minus(24, ChronoUnit.HOURS);
            default            -> Instant.now().minus(1,  ChronoUnit.HOURS);
        };

        List<GatewayTrafficStat> stats = routeId != null
                ? trafficRepo.findByRoute(routeId, tenantId, from, Instant.now())
                : trafficRepo.findByTenant(tenantId, from, Instant.now(), 1000);

        metrics.recordStatsQuery(tenantId);
        return engine.aggregateTrafficStats(stats, routeId, w);
    }

    // ══ GW-014: Get Gateway Health ═════════════════════════════════════
    @Transactional(readOnly = true)
    public Map<String, Object> getGatewayHealth(String tenantId) {
        long totalRoutes  = routeRepo.countTotal(tenantId);
        long activeRoutes = routeRepo.countByStatus(GatewayRoute.RouteStatus.ACTIVE, tenantId);
        long totalPolicies = policyRepo.countTotal(tenantId);

        Map<String, Object> health = new LinkedHashMap<>();
        health.put("tenantId",      tenantId);
        health.put("status",        activeRoutes > 0 ? "UP" : "DEGRADED");
        health.put("totalRoutes",   totalRoutes);
        health.put("activeRoutes",  activeRoutes);
        health.put("draftRoutes",   routeRepo.countByStatus(GatewayRoute.RouteStatus.DRAFT, tenantId));
        health.put("totalPolicies", totalPolicies);
        health.put("checkedAt",     Instant.now());
        return health;
    }

    // ══ GW-015: Ingest Traffic Stats (from gateway proxy) ══════════════
    @Transactional
    public void ingestTrafficStats(IngestTrafficRequest req, String tenantId) {
        GatewayTrafficStat stat = GatewayTrafficStat.builder()
                .id(UUID.randomUUID().toString())
                .tenantId(tenantId)
                .routeId(req.getRouteId())
                .routeName(req.getRouteName())
                .requestCount(req.getRequestCount())
                .successCount(req.getSuccessCount())
                .clientErrors(req.getClientErrors())
                .serverErrors(req.getServerErrors())
                .rateLimitedCount(req.getRateLimitedCount())
                .blockedCount(req.getBlockedCount())
                .upstreamTimeouts(req.getUpstreamTimeouts())
                .latencyP50Ms(req.getLatencyP50Ms())
                .latencyP95Ms(req.getLatencyP95Ms())
                .latencyP99Ms(req.getLatencyP99Ms())
                .latencyAvgMs(req.getLatencyAvgMs())
                .bytesIn(req.getBytesIn())
                .bytesOut(req.getBytesOut())
                .bucketStart(req.getBucketStart() != null ? req.getBucketStart() : Instant.now())
                .bucketEnd(req.getBucketEnd() != null ? req.getBucketEnd() : Instant.now())
                .windowSize(req.getWindowSize() != null ? req.getWindowSize() : "MINUTE")
                .collectedAt(Instant.now())
                .build();

        trafficRepo.save(stat);

        // Update route denormalized stats
        if (req.getRouteId() != null) {
            routeRepo.findById(req.getRouteId(), tenantId).ifPresent(route -> {
                route.recordRequest(req.getServerErrors() == 0, (long) req.getLatencyAvgMs());
                routeRepo.save(route);
            });
        }
    }

    // ══ GW-016: Reload Routing Table ══════════════════════════════════
    @Transactional(readOnly = true)
    public Map<String, Object> reloadRoutes(String tenantId) {
        List<GatewayRoute> activeRoutes = routeRepo.findActive(tenantId);
        List<GatewayPolicy> activePolicies = policyRepo.findActive(tenantId);

        Map<String, Object> snapshot = engine.buildRoutingTableSnapshot(activeRoutes, activePolicies, tenantId);
        cache.evictRoutes(tenantId);
        eventProducer.publishRoutingTableReloaded(tenantId, activeRoutes.size());

        log.info("GW-016: routing table reloaded tenant=[{}] routes=[{}] policies=[{}]",
                tenantId, activeRoutes.size(), activePolicies.size());
        return snapshot;
    }

    // ══════════════════════════════════════════════════════════════════
    // INTERNAL / MESH — GW-017 to GW-020
    // ══════════════════════════════════════════════════════════════════

    // ══ GW-017: Internal resolve route (mesh endpoint) ════════════════
    @Transactional(readOnly = true)
    public GatewayRouteResponse resolveRoute(String path, String method, String tenantId) {
        List<GatewayRoute> active = routeRepo.findActive(tenantId);
        List<GatewayRoute> sorted = engine.sortByPriority(active);

        for (GatewayRoute route : sorted) {
            if (matchesPath(path, route.getPath())
                    && (route.getMethods() == null || route.getMethods().isEmpty()
                        || route.getMethods().contains(method != null ? method.toUpperCase() : "GET"))) {
                return engine.toRouteResponse(route);
            }
        }
        return GatewayRouteResponse.notFound(path);
    }

    // ══ GW-018: List Policies ══════════════════════════════════════════
    @Transactional(readOnly = true)
    public List<GatewayPolicyApiResponse> listPolicies(String tenantId, String type,
                                                        int page, int size) {
        List<GatewayPolicy> policies;
        if (type != null && !type.isBlank()) {
            try {
                GatewayPolicy.PolicyType pt = GatewayPolicy.PolicyType.valueOf(type.toUpperCase());
                policies = policyRepo.findByType(pt, tenantId);
            } catch (Exception e) {
                policies = policyRepo.findAll(tenantId, size, page * size);
            }
        } else {
            policies = policyRepo.findAll(tenantId, size, page * size);
        }
        return policies.stream().map(GatewayPolicyApiResponse::from).collect(Collectors.toList());
    }

    // ══ GW-018 (keyset/seek): List Policies — priority-ordered, constant-cost deep pages ══
    @Transactional(readOnly = true)
    public GatewayPolicyCursorResponse listPoliciesSeek(String tenantId, String cursor, int size) {
        GatewayPolicyRepository.CursorPage p = policyRepo.findAllKeyset(tenantId, cursor, size);
        return GatewayPolicyCursorResponse.builder()
                .policies(p.policies().stream().map(GatewayPolicyApiResponse::from).collect(Collectors.toList()))
                .nextCursor(p.nextCursor())
                .pageSize(size)
                .build();
    }

    // ══ GW-019: Gateway Statistics ════════════════════════════════════
    @Transactional(readOnly = true)
    public GatewayStatsResponse getStats(String tenantId) {
        long totalRoutes    = routeRepo.countTotal(tenantId);
        long activeRoutes   = routeRepo.countByStatus(GatewayRoute.RouteStatus.ACTIVE, tenantId);
        long draftRoutes    = routeRepo.countByStatus(GatewayRoute.RouteStatus.DRAFT, tenantId);
        long suspendedRoutes = routeRepo.countByStatus(GatewayRoute.RouteStatus.SUSPENDED, tenantId);
        long totalPolicies  = policyRepo.countTotal(tenantId);
        long activePolicies = policyRepo.findActive(tenantId).size();
        long rlPolicies     = policyRepo.countByType(GatewayPolicy.PolicyType.RATE_LIMIT, tenantId);
        long authPolicies   = policyRepo.countByType(GatewayPolicy.PolicyType.JWT_VALIDATION, tenantId);

        // Traffic last hour
        Instant hourAgo = Instant.now().minus(1, ChronoUnit.HOURS);
        List<GatewayTrafficStat> hourStats = trafficRepo.findByTenant(tenantId, hourAgo, Instant.now(), 10000);
        long reqLastHour = hourStats.stream().mapToLong(s -> s.getRequestCount() != null ? s.getRequestCount() : 0L).sum();

        return GatewayStatsResponse.builder()
                .totalRoutes(totalRoutes).activeRoutes(activeRoutes)
                .draftRoutes(draftRoutes).suspendedRoutes(suspendedRoutes)
                .totalPolicies(totalPolicies).activePolicies(activePolicies)
                .rateLimitPolicies(rlPolicies).authPolicies(authPolicies)
                .requestsLastHour(reqLastHour)
                .build();
    }

    // ══ GW-020: Cleanup old traffic stats ════════════════════════════
    @Transactional
    public Map<String, Object> cleanupOldStats(String tenantId, int retentionDays) {
        Instant cutoff = Instant.now().minus(retentionDays, ChronoUnit.DAYS);
        trafficRepo.deleteOlderThan(cutoff, tenantId);
        log.info("GW-020: traffic stats cleaned up olderThan=[{}] tenant=[{}]", cutoff, tenantId);
        return Map.of("cleanedBefore", cutoff, "tenantId", tenantId, "cleanedAt", Instant.now());
    }

    // ── Scheduled: cleanup expired sessions & stats ───────────────────
    @Scheduled(fixedDelay = 3_600_000) // hourly
    public void scheduledCleanup() {
        try {
            Instant cutoff = Instant.now().minus(30, ChronoUnit.DAYS);
            trafficRepo.deleteOlderThan(cutoff, "ALL_TENANTS");
            log.debug("GW: scheduled traffic stats cleanup complete");
        } catch (Exception e) {
            log.warn("GW: scheduled cleanup failed: {}", e.getMessage());
        }
    }

    // ── Private helpers ───────────────────────────────────────────────

    private int attachPolicyToRoutes(String policyId, List<String> routeIds, String tenantId) {
        int count = 0;
        for (String routeId : routeIds) {
            routeRepo.findById(routeId, tenantId).ifPresent(route -> {
                if (route.getPolicyIds() == null) route.setPolicyIds(new ArrayList<>());
                if (!route.getPolicyIds().contains(policyId)) {
                    route.getPolicyIds().add(policyId);
                    route.bumpVersion();
                    routeRepo.save(route);
                    cache.evictRoute(routeId, tenantId);
                }
            });
            count++;
        }
        return count;
    }

    private boolean matchesPath(String requestPath, String routePath) {
        if (requestPath == null || routePath == null) return false;
        if (routePath.endsWith("/**")) {
            String prefix = routePath.substring(0, routePath.length() - 3);
            return requestPath.startsWith(prefix);
        }
        if (routePath.endsWith("/*")) {
            String prefix = routePath.substring(0, routePath.length() - 2);
            String remaining = requestPath.substring(Math.min(prefix.length(), requestPath.length()));
            return requestPath.startsWith(prefix) && !remaining.contains("/");
        }
        return requestPath.equals(routePath);
    }
}
