package com.enterprise.security.application.domain.port;

import com.enterprise.security.application.domain.model.GatewayTrafficStat;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * GatewayTrafficStatRepository — persistence port for GatewayTrafficStat.
 * Optimised for time-series reads and aggregation queries.
 */
public interface GatewayTrafficStatRepository {
    GatewayTrafficStat save(GatewayTrafficStat stat);
    List<GatewayTrafficStat> findByRoute(String routeId, String tenantId,
                                          Instant from, Instant to);
    List<GatewayTrafficStat> findByTenant(String tenantId, Instant from, Instant to, int limit);
    Optional<GatewayTrafficStat> findLatestByRoute(String routeId, String tenantId);

    // Aggregation
    long sumRequestCount(String routeId, String tenantId, Instant from, Instant to);
    long sumErrorCount(String routeId, String tenantId, Instant from, Instant to);
    Double avgLatencyMs(String routeId, String tenantId, Instant from, Instant to);

    // Cleanup
    void deleteOlderThan(Instant before, String tenantId);
}
