package com.enterprise.security.application.domain.port;

import com.enterprise.security.application.domain.model.GatewayPolicy;

import java.util.List;
import java.util.Optional;

/**
 * GatewayPolicyRepository — persistence port for GatewayPolicy.
 */
public interface GatewayPolicyRepository {
    GatewayPolicy save(GatewayPolicy policy);
    Optional<GatewayPolicy> findById(String id, String tenantId);
    Optional<GatewayPolicy> findByName(String name, String tenantId);
    List<GatewayPolicy> findAll(String tenantId, int limit, int offset);
    /** Keyset (seek) page ordered by priority — constant-cost deep pages, no OFFSET. */
    CursorPage findAllKeyset(String tenantId, String cursor, int size);
    List<GatewayPolicy> findActive(String tenantId);
    List<GatewayPolicy> findByType(GatewayPolicy.PolicyType type, String tenantId);
    List<GatewayPolicy> findByRouteId(String routeId, String tenantId);
    void delete(String id, String tenantId);
    boolean existsByName(String name, String tenantId);
    long countTotal(String tenantId);
    long countByType(GatewayPolicy.PolicyType type, String tenantId);

    /** Keyset page: rows plus an opaque nextCursor (null on the last page). No COUNT. */
    record CursorPage(List<GatewayPolicy> policies, String nextCursor) {}
}
