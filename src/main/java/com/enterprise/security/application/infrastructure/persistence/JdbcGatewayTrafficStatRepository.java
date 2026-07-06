package com.enterprise.security.application.infrastructure.persistence;

import com.enterprise.security.application.domain.model.GatewayTrafficStat;
import com.enterprise.security.application.domain.port.GatewayTrafficStatRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class JdbcGatewayTrafficStatRepository implements GatewayTrafficStatRepository {

    private final JdbcTemplate jdbc;

    private static final String SAVE_SQL = com.enterprise.security.kernel.sql.upsert.Upsert
            .into("gateway_traffic_stats")
            .bind("id").bind("tenant_id").bind("route_id").bind("route_name")
            .bind("request_count").bind("success_count").bind("client_errors").bind("server_errors")
            .bind("rate_limited_count").bind("blocked_count").bind("upstream_timeouts").bind("circuit_breaker_trips")
            .bind("latency_p50_ms").bind("latency_p95_ms").bind("latency_p99_ms").bind("latency_avg_ms")
            .bind("requests_per_second").bind("bytes_in").bind("bytes_out")
            .bindCast("bucket_start", "timestamptz").bindCast("bucket_end", "timestamptz").bind("window_size")
            .expr("collected_at", "NOW()")
            .onConflict("tenant_id", "route_id", "bucket_start", "window_size")
            .doUpdateRaw(new java.util.LinkedHashMap<>() {{
                put("request_count", "EXCLUDED.request_count");
                put("success_count", "EXCLUDED.success_count");
                put("client_errors", "EXCLUDED.client_errors");
                put("server_errors", "EXCLUDED.server_errors");
                put("rate_limited_count", "EXCLUDED.rate_limited_count");
                put("latency_p99_ms", "EXCLUDED.latency_p99_ms");
                put("latency_avg_ms", "EXCLUDED.latency_avg_ms");
                put("bytes_in", "EXCLUDED.bytes_in");
                put("collected_at", "NOW()");
            }})
            .build();

    @Override
    public GatewayTrafficStat save(GatewayTrafficStat s) {
        jdbc.update(SAVE_SQL,
                s.getId(), s.getTenantId(), s.getRouteId(), s.getRouteName(),
                s.getRequestCount(), s.getSuccessCount(), s.getClientErrors(), s.getServerErrors(),
                s.getRateLimitedCount(), s.getBlockedCount(), s.getUpstreamTimeouts(),
                s.getCircuitBreakerTrips(),
                s.getLatencyP50Ms(), s.getLatencyP95Ms(), s.getLatencyP99Ms(), s.getLatencyAvgMs(),
                s.getRequestsPerSecond(), s.getBytesIn(), s.getBytesOut(),
                ts(s.getBucketStart()), ts(s.getBucketEnd()), s.getWindowSize());
        return s;
    }

    @Override
    public List<GatewayTrafficStat> findByRoute(String routeId, String tenantId,
                                                  Instant from, Instant to) {
        return jdbc.query("""
            SELECT * FROM gateway_traffic_stats
            WHERE route_id=? AND tenant_id=? AND bucket_start>=?::timestamptz AND bucket_start<=?::timestamptz
            ORDER BY bucket_start ASC
            """, this::map, routeId, tenantId, ts(from), ts(to));
    }

    @Override
    public List<GatewayTrafficStat> findByTenant(String tenantId, Instant from, Instant to, int limit) {
        return jdbc.query("""
            SELECT * FROM gateway_traffic_stats
            WHERE tenant_id=? AND bucket_start>=?::timestamptz AND bucket_start<=?::timestamptz
            ORDER BY bucket_start DESC LIMIT ?
            """, this::map, tenantId, ts(from), ts(to), limit);
    }

    @Override
    public Optional<GatewayTrafficStat> findLatestByRoute(String routeId, String tenantId) {
        try {
            List<GatewayTrafficStat> l = jdbc.query("""
                SELECT * FROM gateway_traffic_stats WHERE route_id=? AND tenant_id=?
                ORDER BY bucket_start DESC LIMIT 1
                """, this::map, routeId, tenantId);
            return l.isEmpty() ? Optional.empty() : Optional.of(l.get(0));
        } catch (Exception e) { return Optional.empty(); }
    }

    @Override
    public long sumRequestCount(String routeId, String tenantId, Instant from, Instant to) {
        Long c = jdbc.queryForObject("""
            SELECT COALESCE(SUM(request_count),0) FROM gateway_traffic_stats
            WHERE route_id=? AND tenant_id=? AND bucket_start>=?::timestamptz AND bucket_start<=?::timestamptz
            """, Long.class, routeId, tenantId, ts(from), ts(to));
        return c != null ? c : 0L;
    }

    @Override
    public long sumErrorCount(String routeId, String tenantId, Instant from, Instant to) {
        Long c = jdbc.queryForObject("""
            SELECT COALESCE(SUM(client_errors+server_errors),0) FROM gateway_traffic_stats
            WHERE route_id=? AND tenant_id=? AND bucket_start>=?::timestamptz AND bucket_start<=?::timestamptz
            """, Long.class, routeId, tenantId, ts(from), ts(to));
        return c != null ? c : 0L;
    }

    @Override
    public Double avgLatencyMs(String routeId, String tenantId, Instant from, Instant to) {
        return jdbc.queryForObject("""
            SELECT AVG(latency_avg_ms) FROM gateway_traffic_stats
            WHERE route_id=? AND tenant_id=? AND bucket_start>=?::timestamptz AND bucket_start<=?::timestamptz
            AND latency_avg_ms IS NOT NULL
            """, Double.class, routeId, tenantId, ts(from), ts(to));
    }

    @Override
    public void deleteOlderThan(Instant before, String tenantId) {
        if ("ALL_TENANTS".equals(tenantId)) {
            jdbc.update("DELETE FROM gateway_traffic_stats WHERE bucket_start<?::timestamptz", ts(before));
        } else {
            jdbc.update("DELETE FROM gateway_traffic_stats WHERE tenant_id=? AND bucket_start<?::timestamptz",
                    tenantId, ts(before));
        }
    }

    private GatewayTrafficStat map(ResultSet rs, int rn) throws SQLException {
        return GatewayTrafficStat.builder()
                .id(rs.getString("id")).tenantId(rs.getString("tenant_id"))
                .routeId(rs.getString("route_id")).routeName(rs.getString("route_name"))
                .requestCount(rs.getObject("request_count", Long.class))
                .successCount(rs.getObject("success_count", Long.class))
                .clientErrors(rs.getObject("client_errors", Long.class))
                .serverErrors(rs.getObject("server_errors", Long.class))
                .rateLimitedCount(rs.getObject("rate_limited_count", Long.class))
                .blockedCount(rs.getObject("blocked_count", Long.class))
                .upstreamTimeouts(rs.getObject("upstream_timeouts", Long.class))
                .circuitBreakerTrips(rs.getObject("circuit_breaker_trips", Long.class))
                .latencyP50Ms(rs.getObject("latency_p50_ms", Double.class))
                .latencyP95Ms(rs.getObject("latency_p95_ms", Double.class))
                .latencyP99Ms(rs.getObject("latency_p99_ms", Double.class))
                .latencyAvgMs(rs.getObject("latency_avg_ms", Double.class))
                .requestsPerSecond(rs.getObject("requests_per_second", Double.class))
                .bytesIn(rs.getObject("bytes_in", Long.class))
                .bytesOut(rs.getObject("bytes_out", Long.class))
                .bucketStart(ti(rs.getString("bucket_start")))
                .bucketEnd(ti(rs.getString("bucket_end")))
                .windowSize(rs.getString("window_size"))
                .collectedAt(ti(rs.getString("collected_at")))
                .build();
    }

    private String ts(Instant v) { return v != null ? v.toString() : null; }
    private Instant ti(String v) {
        if (v == null) return null; try { return Instant.parse(v); } catch (Exception e) { return null; }
    }
}
