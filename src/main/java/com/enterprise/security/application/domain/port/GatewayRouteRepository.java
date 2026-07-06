package com.enterprise.security.application.domain.port;

import com.enterprise.security.application.domain.model.GatewayRoute;

import java.util.List;
import java.util.Optional;

/**
 * GatewayRouteRepository — persistence port for GatewayRoute aggregate.
 */
public interface GatewayRouteRepository {
    GatewayRoute save(GatewayRoute route);
    Optional<GatewayRoute> findById(String id, String tenantId);
    Optional<GatewayRoute> findByName(String name, String tenantId);
    List<GatewayRoute> findAll(String tenantId, int limit, int offset);
    /** Keyset (seek) page ordered by priority — constant-cost deep pages, no OFFSET. */
    CursorPage findAllKeyset(String tenantId, String cursor, int size);
    List<GatewayRoute> findActive(String tenantId);
    List<GatewayRoute> findByStatus(GatewayRoute.RouteStatus status, String tenantId);
    List<GatewayRoute> findByPath(String pathPattern, String tenantId);
    void delete(String id, String tenantId);
    boolean existsByName(String name, String tenantId);
    boolean existsByPath(String path, String tenantId);
    long countTotal(String tenantId);
    long countByStatus(GatewayRoute.RouteStatus status, String tenantId);

    /** Keyset page: rows plus an opaque nextCursor (null on the last page). No COUNT. */
    record CursorPage(List<GatewayRoute> routes, String nextCursor) {}
}
