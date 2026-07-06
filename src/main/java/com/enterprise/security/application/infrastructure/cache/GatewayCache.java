package com.enterprise.security.application.infrastructure.cache;

import com.enterprise.security.application.api.rest.v1.gateway.dto.response.GatewayRouteApiResponse;
import com.enterprise.security.kernel.cache.TenantCache;
import com.fasterxml.jackson.core.type.TypeReference;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

/**
 * GatewayCache — gateway route cache backed by the shared {@link TenantCache} (tenant-scoped keys).
 * 60s per-route, 30s for the route list (routes change on activate/deactivate).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GatewayCache {

    private final TenantCache cache;

    private static final String ROUTE_NS  = "gw:route";
    private static final String ROUTES_NS = "gw:routes";
    private static final String ROUTES_KEY = "all";
    private static final Duration TTL_ROUTE  = Duration.ofSeconds(60);
    private static final Duration TTL_ROUTES = Duration.ofSeconds(30);

    public GatewayRouteApiResponse getRoute(String id, String tenantId) {
        return cache.get(tenantId, ROUTE_NS, id, GatewayRouteApiResponse.class).orElse(null);
    }

    public void putRoute(String id, GatewayRouteApiResponse r, String tenantId) {
        cache.put(tenantId, ROUTE_NS, id, r, TTL_ROUTE);
    }

    public void evictRoute(String id, String tenantId) {
        cache.evict(tenantId, ROUTE_NS, id);
    }

    public List<GatewayRouteApiResponse> getRoutes(String tenantId) {
        return cache.get(tenantId, ROUTES_NS, ROUTES_KEY,
                new TypeReference<List<GatewayRouteApiResponse>>() {}).orElse(null);
    }

    public void putRoutes(String tenantId, List<GatewayRouteApiResponse> routes) {
        cache.put(tenantId, ROUTES_NS, ROUTES_KEY, routes, TTL_ROUTES);
    }

    public void evictRoutes(String tenantId) {
        cache.evict(tenantId, ROUTES_NS, ROUTES_KEY);
    }
}
