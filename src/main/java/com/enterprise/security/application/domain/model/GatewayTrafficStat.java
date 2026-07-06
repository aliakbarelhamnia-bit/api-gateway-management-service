package com.enterprise.security.application.domain.model;

import lombok.*;

import java.time.Instant;
import java.util.UUID;

/**
 * GatewayTrafficStat — time-series traffic snapshot for a route.
 *
 * Collected by the gateway proxy and written to this service via the
 * traffic ingestion endpoint (GW-015). Used for analytics queries.
 *
 * Resolution: 1-minute buckets (configurable)
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GatewayTrafficStat {

    private String  id;
    private String  tenantId;
    private String  routeId;
    private String  routeName;

    // ── Request counters ──────────────────────────────────────────
    private Long    requestCount;
    private Long    successCount;    // 2xx
    private Long    clientErrors;    // 4xx
    private Long    serverErrors;    // 5xx
    private Long    rateLimitedCount;
    private Long    blockedCount;    // IP block, auth failure

    // ── Latency (milliseconds) ────────────────────────────────────
    private Double  latencyP50Ms;
    private Double  latencyP95Ms;
    private Double  latencyP99Ms;
    private Double  latencyMaxMs;
    private Double  latencyAvgMs;

    // ── Throughput ────────────────────────────────────────────────
    private Double  requestsPerSecond;
    private Long    bytesIn;
    private Long    bytesOut;

    // ── Upstream ──────────────────────────────────────────────────
    private Long    upstreamTimeouts;
    private Long    circuitBreakerTrips;

    // ── Time bucket ───────────────────────────────────────────────
    private Instant bucketStart;    // start of measurement window
    private Instant bucketEnd;
    private String  windowSize;     // MINUTE | HOUR | DAY

    private Instant collectedAt;

    public static GatewayTrafficStat create(String tenantId, String routeId, String routeName,
                                             String windowSize) {
        Instant now = Instant.now();
        return GatewayTrafficStat.builder()
                .id(UUID.randomUUID().toString())
                .tenantId(tenantId).routeId(routeId).routeName(routeName)
                .windowSize(windowSize)
                .requestCount(0L).successCount(0L).clientErrors(0L).serverErrors(0L)
                .rateLimitedCount(0L).blockedCount(0L).upstreamTimeouts(0L).circuitBreakerTrips(0L)
                .bytesIn(0L).bytesOut(0L)
                .bucketStart(now).collectedAt(now).build();
    }

    public double errorRatePercent() {
        if (requestCount == null || requestCount == 0) return 0.0;
        long errors = (clientErrors != null ? clientErrors : 0L)
                    + (serverErrors != null ? serverErrors : 0L);
        return errors * 100.0 / requestCount;
    }
}

/**
 * GatewayStats — aggregated statistics for the gateway management dashboard.
 */
@Getter
@Builder
class GatewayStatsModel {
    private long totalRoutes;
    private long activeRoutes;
    private long draftRoutes;
    private long suspendedRoutes;

    private long totalPolicies;
    private long activePolicies;
    private long rateLimitPolicies;
    private long authPolicies;

    private long requestsLastHour;
    private long requestsLastDay;
    private double errorRatePercent;
    private double avgLatencyMs;

    private long openCircuitBreakers;
    private long rateLimitedRequests;
}
