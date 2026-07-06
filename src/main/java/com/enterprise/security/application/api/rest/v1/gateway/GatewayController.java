package com.enterprise.security.application.api.rest.v1.gateway;

import com.enterprise.security.application.api.common.envelope.ApiResponse;
import com.enterprise.security.application.api.rest.v1.gateway.dto.request.*;
import com.enterprise.security.application.api.rest.v1.gateway.dto.response.*;
import com.enterprise.security.application.application.service.GatewayManagementService;
import com.enterprise.security.application.infrastructure.ratelimit.GatewayRateLimiter;
import com.enterprise.security.gateway.core.dto.GatewayRouteResponse;
import com.enterprise.security.gateway.core.dto.GatewayTrafficResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * GatewayController — 20 REST endpoints (GW-001 to GW-020)
 *
 * ── Route Management ───────────────────────────────────────────────────────
 *   POST   /api/v1/gateway/routes              GW-001  Create route
 *   GET    /api/v1/gateway/routes/{id}         GW-002  Get route
 *   PUT    /api/v1/gateway/routes/{id}         GW-003  Replace route
 *   PATCH  /api/v1/gateway/routes/{id}         GW-004  Patch route
 *   POST   /api/v1/gateway/routes/{id}/activate    GW-005a Activate
 *   POST   /api/v1/gateway/routes/{id}/deactivate  GW-005b Deactivate
 *   DELETE /api/v1/gateway/routes/{id}         GW-006  Delete route
 *   GET    /api/v1/gateway/routes              GW-007  List routes
 *
 * ── Policy Management ──────────────────────────────────────────────────────
 *   POST   /api/v1/gateway/policies            GW-008  Create policy
 *   GET    /api/v1/gateway/policies/{id}       GW-009  Get policy
 *   PATCH  /api/v1/gateway/policies/{id}       GW-010  Update policy
 *   DELETE /api/v1/gateway/policies/{id}       GW-011  Delete policy
 *   POST   /api/v1/gateway/policies/{id}/attach GW-012 Attach to routes
 *
 * ── Traffic & Health ───────────────────────────────────────────────────────
 *   GET    /api/v1/gateway/traffic/stats       GW-013  Traffic stats
 *   GET    /api/v1/gateway/health              GW-014  Gateway health
 *   POST   /api/v1/gateway/traffic/ingest      GW-015  Ingest stats
 *   POST   /api/v1/gateway/routes/reload       GW-016  Reload routing table
 *
 * ── Internal / Mesh ────────────────────────────────────────────────────────
 *   POST   /internal/gateway/resolve           GW-017  Resolve route (mesh)
 *   GET    /api/v1/gateway/policies            GW-018  List policies
 *   GET    /api/v1/gateway/stats               GW-019  Dashboard stats
 *   DELETE /api/v1/gateway/traffic/cleanup     GW-020  Cleanup old stats
 */
@RestController
@RequiredArgsConstructor
public class GatewayController {

    private final GatewayManagementService service;
    private final GatewayRateLimiter       rateLimiter;

    private static final String TENANT = "X-Tenant-Id";
    private static final String USER   = "X-User-Id";

    // ══════════════════════════════════════════════════════════════════
    // ROUTE MANAGEMENT — GW-001 to GW-007
    // ══════════════════════════════════════════════════════════════════

    // ── GW-001: Create Route ───────────────────────────────────────────
    @PostMapping("/api/v1/gateway/routes")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<GatewayRouteApiResponse> createRoute(
            @Valid @RequestBody CreateRouteRequest req,
            @RequestHeader(TENANT) String tenantId,
            @RequestHeader(value = USER, required = false) String userId) {
        rateLimiter.checkWrite(tenantId);
        if (req.getRequestedBy() == null) req.setRequestedBy(userId != null ? userId : "system");
        return ApiResponse.success(service.createRoute(req, tenantId),
                "GW_201", "Route created", null, null);
    }

    // ── GW-002: Get Route ──────────────────────────────────────────────
    @GetMapping("/api/v1/gateway/routes/{id}")
    public ApiResponse<GatewayRouteApiResponse> getRoute(
            @PathVariable String id,
            @RequestHeader(TENANT) String tenantId) {
        return ApiResponse.success(service.getRoute(id, tenantId),
                "GW_200", "OK", null, null);
    }

    // ── GW-003: Replace Route (full update) ────────────────────────────
    @PutMapping("/api/v1/gateway/routes/{id}")
    public ApiResponse<GatewayRouteApiResponse> replaceRoute(
            @PathVariable String id,
            @Valid @RequestBody CreateRouteRequest req,
            @RequestHeader(TENANT) String tenantId,
            @RequestHeader(value = USER, required = false) String userId) {
        rateLimiter.checkWrite(tenantId);
        if (req.getRequestedBy() == null) req.setRequestedBy(userId != null ? userId : "system");
        return ApiResponse.success(service.replaceRoute(id, req, tenantId),
                "GW_200", "Route replaced", null, null);
    }

    // ── GW-004: Patch Route (partial update) ───────────────────────────
    @PatchMapping("/api/v1/gateway/routes/{id}")
    public ApiResponse<GatewayRouteApiResponse> patchRoute(
            @PathVariable String id,
            @RequestBody PatchRouteRequest req,
            @RequestHeader(TENANT) String tenantId,
            @RequestHeader(value = USER, required = false) String userId) {
        rateLimiter.checkWrite(tenantId);
        if (req.getRequestedBy() == null) req.setRequestedBy(userId != null ? userId : "system");
        return ApiResponse.success(service.patchRoute(id, req, tenantId),
                "GW_200", "Route patched", null, null);
    }

    // ── GW-005a: Activate Route ────────────────────────────────────────
    @PostMapping("/api/v1/gateway/routes/{id}/activate")
    public ApiResponse<GatewayRouteApiResponse> activateRoute(
            @PathVariable String id,
            @RequestHeader(TENANT) String tenantId) {
        rateLimiter.checkWrite(tenantId);
        return ApiResponse.success(service.setRouteStatus(id, true, tenantId),
                "GW_200", "Route activated", null, null);
    }

    // ── GW-005b: Deactivate Route ──────────────────────────────────────
    @PostMapping("/api/v1/gateway/routes/{id}/deactivate")
    public ApiResponse<GatewayRouteApiResponse> deactivateRoute(
            @PathVariable String id,
            @RequestHeader(TENANT) String tenantId) {
        rateLimiter.checkWrite(tenantId);
        return ApiResponse.success(service.setRouteStatus(id, false, tenantId),
                "GW_200", "Route deactivated", null, null);
    }

    // ── GW-006: Delete Route ───────────────────────────────────────────
    @DeleteMapping("/api/v1/gateway/routes/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteRoute(
            @PathVariable String id,
            @RequestHeader(TENANT) String tenantId) {
        rateLimiter.checkWrite(tenantId);
        service.deleteRoute(id, tenantId);
    }

    // ── GW-007: List Routes ────────────────────────────────────────────
    @GetMapping("/api/v1/gateway/routes")
    public ApiResponse<List<GatewayRouteApiResponse>> listRoutes(
            @RequestHeader(TENANT) String tenantId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        rateLimiter.checkRead(tenantId);
        return ApiResponse.success(service.listRoutes(tenantId, status, page, size),
                "GW_200", "OK", null, null);
    }

    // ── GW-007 (keyset/seek): List Routes ──────────────────────────────
    @GetMapping("/api/v1/gateway/routes/seek")
    public ApiResponse<GatewayRouteCursorResponse> listRoutesSeek(
            @RequestHeader(TENANT) String tenantId,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "50") int size) {
        rateLimiter.checkRead(tenantId);
        return ApiResponse.success(service.listRoutesSeek(tenantId, cursor, size),
                "GW_200", "OK", null, null);
    }

    // ══════════════════════════════════════════════════════════════════
    // POLICY MANAGEMENT — GW-008 to GW-012
    // ══════════════════════════════════════════════════════════════════

    // ── GW-008: Create Policy ──────────────────────────────────────────
    @PostMapping("/api/v1/gateway/policies")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<GatewayPolicyApiResponse> createPolicy(
            @Valid @RequestBody CreatePolicyRequest req,
            @RequestHeader(TENANT) String tenantId,
            @RequestHeader(value = USER, required = false) String userId) {
        rateLimiter.checkWrite(tenantId);
        if (req.getRequestedBy() == null) req.setRequestedBy(userId != null ? userId : "system");
        return ApiResponse.success(service.createPolicy(req, tenantId),
                "GW_201", "Policy created", null, null);
    }

    // ── GW-009: Get Policy ─────────────────────────────────────────────
    @GetMapping("/api/v1/gateway/policies/{id}")
    public ApiResponse<GatewayPolicyApiResponse> getPolicy(
            @PathVariable String id,
            @RequestHeader(TENANT) String tenantId) {
        return ApiResponse.success(service.getPolicy(id, tenantId),
                "GW_200", "OK", null, null);
    }

    // ── GW-010: Update Policy ──────────────────────────────────────────
    @PatchMapping("/api/v1/gateway/policies/{id}")
    public ApiResponse<GatewayPolicyApiResponse> updatePolicy(
            @PathVariable String id,
            @RequestBody CreatePolicyRequest req,
            @RequestHeader(TENANT) String tenantId) {
        rateLimiter.checkWrite(tenantId);
        return ApiResponse.success(service.updatePolicy(id, req, tenantId),
                "GW_200", "Policy updated", null, null);
    }

    // ── GW-011: Delete Policy ──────────────────────────────────────────
    @DeleteMapping("/api/v1/gateway/policies/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePolicy(
            @PathVariable String id,
            @RequestHeader(TENANT) String tenantId) {
        rateLimiter.checkWrite(tenantId);
        service.deletePolicy(id, tenantId);
    }

    // ── GW-012: Attach Policy to Routes ───────────────────────────────
    @PostMapping("/api/v1/gateway/policies/{id}/attach")
    public ApiResponse<Map<String, Object>> attachPolicy(
            @PathVariable String id,
            @RequestBody AttachPolicyRequest req,
            @RequestHeader(TENANT) String tenantId) {
        rateLimiter.checkWrite(tenantId);
        return ApiResponse.success(service.attachPolicy(id, req, tenantId),
                "GW_200", "Policy attached", null, null);
    }

    // ══════════════════════════════════════════════════════════════════
    // TRAFFIC & HEALTH — GW-013 to GW-016
    // ══════════════════════════════════════════════════════════════════

    // ── GW-013: Traffic Statistics ────────────────────────────────────
    @GetMapping("/api/v1/gateway/traffic/stats")
    public ApiResponse<GatewayTrafficResponse> getTrafficStats(
            @RequestHeader(TENANT) String tenantId,
            @RequestParam(required = false) String routeId,
            @RequestParam(defaultValue = "LAST_HOUR") String window) {
        return ApiResponse.success(service.getTrafficStats(routeId, window, tenantId),
                "GW_200", "OK", null, null);
    }

    // ── GW-014: Gateway Health ─────────────────────────────────────────
    @GetMapping("/api/v1/gateway/health")
    public ApiResponse<Map<String, Object>> getGatewayHealth(
            @RequestHeader(TENANT) String tenantId) {
        return ApiResponse.success(service.getGatewayHealth(tenantId),
                "GW_200", "OK", null, null);
    }

    // ── GW-015: Ingest Traffic Stats (from gateway proxy) ─────────────
    @PostMapping("/api/v1/gateway/traffic/ingest")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void ingestTrafficStats(
            @RequestBody IngestTrafficRequest req,
            @RequestHeader(TENANT) String tenantId) {
        service.ingestTrafficStats(req, tenantId);
    }

    // ── GW-016: Reload Routing Table ──────────────────────────────────
    @PostMapping("/api/v1/gateway/routes/reload")
    public ApiResponse<Map<String, Object>> reloadRoutes(
            @RequestHeader(TENANT) String tenantId) {
        rateLimiter.checkWrite(tenantId);
        return ApiResponse.success(service.reloadRoutes(tenantId),
                "GW_200", "Routing table reloaded", null, null);
    }

    // ══════════════════════════════════════════════════════════════════
    // INTERNAL / MESH — GW-017 to GW-020
    // ══════════════════════════════════════════════════════════════════

    // ── GW-017: Internal resolve route (mesh) ─────────────────────────
    @PostMapping("/internal/gateway/resolve")
    public GatewayRouteResponse resolveRoute(
            @RequestParam String path,
            @RequestParam(defaultValue = "GET") String method,
            @RequestHeader(TENANT) String tenantId) {
        return service.resolveRoute(path, method, tenantId);
    }

    // ── GW-018: List Policies ──────────────────────────────────────────
    @GetMapping("/api/v1/gateway/policies")
    public ApiResponse<List<GatewayPolicyApiResponse>> listPolicies(
            @RequestHeader(TENANT) String tenantId,
            @RequestParam(required = false) String type,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return ApiResponse.success(service.listPolicies(tenantId, type, page, size),
                "GW_200", "OK", null, null);
    }

    // ── GW-018 (keyset/seek): List Policies ────────────────────────────
    @GetMapping("/api/v1/gateway/policies/seek")
    public ApiResponse<GatewayPolicyCursorResponse> listPoliciesSeek(
            @RequestHeader(TENANT) String tenantId,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "50") int size) {
        return ApiResponse.success(service.listPoliciesSeek(tenantId, cursor, size),
                "GW_200", "OK", null, null);
    }

    // ── GW-019: Dashboard Statistics ──────────────────────────────────
    @GetMapping("/api/v1/gateway/stats")
    public ApiResponse<GatewayStatsResponse> getStats(
            @RequestHeader(TENANT) String tenantId) {
        return ApiResponse.success(service.getStats(tenantId),
                "GW_200", "OK", null, null);
    }

    // ── GW-020: Cleanup Old Traffic Stats ─────────────────────────────
    @DeleteMapping("/api/v1/gateway/traffic/cleanup")
    public ApiResponse<Map<String, Object>> cleanupOldStats(
            @RequestHeader(TENANT) String tenantId,
            @RequestParam(defaultValue = "30") int retentionDays) {
        rateLimiter.checkWrite(tenantId);
        return ApiResponse.success(service.cleanupOldStats(tenantId, retentionDays),
                "GW_200", "Cleanup completed", null, null);
    }
}
