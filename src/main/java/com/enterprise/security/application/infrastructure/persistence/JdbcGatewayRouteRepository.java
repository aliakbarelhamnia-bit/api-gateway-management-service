package com.enterprise.security.application.infrastructure.persistence;

import com.enterprise.security.application.domain.model.GatewayRoute;
import com.enterprise.security.application.domain.port.GatewayRouteRepository;
import com.enterprise.security.kernel.sql.upsert.Upsert;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.*;

@Slf4j
@Repository
@RequiredArgsConstructor
public class JdbcGatewayRouteRepository implements GatewayRouteRepository {

    private final JdbcTemplate  jdbc;
    private final ObjectMapper  mapper;

    /** Atomic upsert via kernel-sql (replaces racy UPDATE-then-INSERT). Conflict = id PK.
     *  last_request_at/published_at added to the INSERT (were UPDATE-only) so EXCLUDED carries them.
     *  The metric columns coalesce to 0 on insert (as before); on the update path EXCLUDED therefore
     *  also coalesces null->0, which is benign for monotonic counters. */
    private static final String UPSERT_SQL = Upsert.into("gateway_routes")
            .bind("id").bind("tenant_id").bind("name").bind("description").bind("type").bind("status")
            .bind("path").bind("host").bindJsonb("methods").bindJsonb("match_headers").bindJsonb("match_query_params")
            .bind("priority").bind("upstream_url").bind("upstream_path").bind("strip_prefix").bindJsonb("upstream_urls")
            .bind("load_balancing_policy").bind("rate_limit_rpm").bind("rate_limit_rps").bind("timeout_ms")
            .bind("retry_attempts").bind("retry_delay_ms").bind("cb_failure_rate_threshold").bind("cb_wait_duration_seconds")
            .bind("auth_required").bindJsonb("required_roles").bindJsonb("required_scopes")
            .bind("cors_enabled").bind("tls_required").bind("csrf_protection")
            .bindJsonb("add_request_headers").bindJsonb("add_response_headers").bindJsonb("remove_request_headers")
            .bindJsonb("policy_ids").bind("active").bind("version")
            .bind("requests_total").bind("requests_last_hour").bind("error_rate_percent").bind("avg_latency_ms")
            .bind("last_request_at").bind("published_at").bind("created_by")
            .expr("created_at", "NOW()").expr("updated_at", "NOW()")
            .onConflict("id")
            .doUpdate("name", "description", "type", "status", "path", "host", "methods", "match_headers",
                    "match_query_params", "priority", "upstream_url", "upstream_path", "strip_prefix",
                    "upstream_urls", "load_balancing_policy", "rate_limit_rpm", "rate_limit_rps", "timeout_ms",
                    "retry_attempts", "retry_delay_ms", "cb_failure_rate_threshold", "cb_wait_duration_seconds",
                    "auth_required", "required_roles", "required_scopes", "cors_enabled", "tls_required",
                    "csrf_protection", "add_request_headers", "add_response_headers", "remove_request_headers",
                    "policy_ids", "active", "version", "requests_total", "requests_last_hour", "error_rate_percent",
                    "avg_latency_ms", "last_request_at", "published_at", "updated_at")
            .build();

    @Override
    public GatewayRoute save(GatewayRoute r) {
        String methods   = serList(r.getMethods());
        String roles     = serList(r.getRequiredRoles());
        String scopes    = serList(r.getRequiredScopes());
        String upUrls    = serList(r.getUpstreamUrls());
        String policies  = serList(r.getPolicyIds());
        String rmReq     = serList(r.getRemoveRequestHeaders());
        String addReq    = serMap(r.getAddRequestHeaders());
        String addResp   = serMap(r.getAddResponseHeaders());
        String matchH    = serMap(r.getMatchHeaders());
        String matchQ    = serMap(r.getMatchQueryParams());

        jdbc.update(UPSERT_SQL,
                r.getId(), r.getTenantId(), r.getName(), r.getDescription(),
                n(r.getType()), n(r.getStatus()), r.getPath(), r.getHost(),
                methods, matchH, matchQ, r.getPriority(),
                r.getUpstreamUrl(), r.getUpstreamPath(), r.getStripPrefix(), upUrls,
                r.getLoadBalancingPolicy(),
                r.getRateLimitRpm(), r.getRateLimitRps(), r.getTimeoutMs(),
                r.getRetryAttempts(), r.getRetryDelayMs(),
                r.getCbFailureRateThreshold(), r.getCbWaitDurationSeconds(),
                b(r.getAuthRequired()), roles, scopes,
                b(r.getCorsEnabled()), b(r.getTlsRequired()), b(r.getCsrfProtection()),
                addReq, addResp, rmReq, policies,
                b(r.getActive()), r.getVersion(),
                r.getRequestsTotal() != null ? r.getRequestsTotal() : 0L,
                r.getRequestsLastHour() != null ? r.getRequestsLastHour() : 0L,
                r.getErrorRatePercent() != null ? r.getErrorRatePercent() : 0.0,
                r.getAvgLatencyMs(),
                ts(r.getLastRequestAt()), ts(r.getPublishedAt()),
                r.getCreatedBy());
        return r;
    }

    @Override public Optional<GatewayRoute> findById(String id, String t) {
        try { return Optional.ofNullable(jdbc.queryForObject(
                "SELECT * FROM gateway_routes WHERE id=? AND tenant_id=?", this::map, id, t));
        } catch (Exception e) { return Optional.empty(); }
    }

    @Override public Optional<GatewayRoute> findByName(String name, String t) {
        try {
            List<GatewayRoute> l = jdbc.query(
                    "SELECT * FROM gateway_routes WHERE name=? AND tenant_id=? LIMIT 1", this::map, name, t);
            return l.isEmpty() ? Optional.empty() : Optional.of(l.get(0));
        } catch (Exception e) { return Optional.empty(); }
    }

    @Override public List<GatewayRoute> findAll(String t, int lim, int off) {
        return jdbc.query("SELECT * FROM gateway_routes WHERE tenant_id=? ORDER BY priority ASC,created_at LIMIT ? OFFSET ?",
                this::map, t, lim, off);
    }

    /** Keyset (seek) variant of {@link #findAll} — constant-cost deep pages, no OFFSET. */
    @Override
    public CursorPage findAllKeyset(
            String t, String cursor, int size) {
        var __p = com.enterprise.security.kernel.sql.pagination.KeysetQuery.page(jdbc,
                "SELECT * FROM gateway_routes WHERE tenant_id=?", java.util.List.of(t),
                "priority", false, size, cursor, this::map, GatewayRoute::getPriority, GatewayRoute::getId);
        return new CursorPage(__p.rows(), __p.nextCursor());
    }

    @Override public List<GatewayRoute> findActive(String t) {
        return jdbc.query("SELECT * FROM gateway_routes WHERE tenant_id=? AND status='ACTIVE' AND active=TRUE ORDER BY priority ASC",
                this::map, t);
    }

    @Override public List<GatewayRoute> findByStatus(GatewayRoute.RouteStatus s, String t) {
        return jdbc.query("SELECT * FROM gateway_routes WHERE tenant_id=? AND status=? ORDER BY priority ASC",
                this::map, t, s.name());
    }

    @Override public List<GatewayRoute> findByPath(String path, String t) {
        return jdbc.query("SELECT * FROM gateway_routes WHERE tenant_id=? AND path LIKE ? ORDER BY priority ASC",
                this::map, t, "%" + path + "%");
    }

    @Override public void delete(String id, String t) {
        jdbc.update("DELETE FROM gateway_routes WHERE id=? AND tenant_id=?", id, t);
    }

    @Override public boolean existsByName(String name, String t) {
        Integer c = jdbc.queryForObject("SELECT COUNT(*) FROM gateway_routes WHERE name=? AND tenant_id=?",
                Integer.class, name, t);
        return c != null && c > 0;
    }

    @Override public boolean existsByPath(String path, String t) {
        Integer c = jdbc.queryForObject("SELECT COUNT(*) FROM gateway_routes WHERE path=? AND tenant_id=?",
                Integer.class, path, t);
        return c != null && c > 0;
    }

    @Override public long countTotal(String t) {
        Long c = jdbc.queryForObject("SELECT COUNT(*) FROM gateway_routes WHERE tenant_id=?", Long.class, t);
        return c != null ? c : 0L;
    }

    @Override public long countByStatus(GatewayRoute.RouteStatus s, String t) {
        Long c = jdbc.queryForObject("SELECT COUNT(*) FROM gateway_routes WHERE tenant_id=? AND status=?",
                Long.class, t, s.name());
        return c != null ? c : 0L;
    }

    // ── Row mapper ────────────────────────────────────────────────────
    private GatewayRoute map(ResultSet rs, int rn) throws SQLException {
        return GatewayRoute.builder()
                .id(rs.getString("id")).tenantId(rs.getString("tenant_id"))
                .name(rs.getString("name")).description(rs.getString("description"))
                .type(se(GatewayRoute.RouteType.class, rs.getString("type")))
                .status(se(GatewayRoute.RouteStatus.class, rs.getString("status")))
                .path(rs.getString("path")).host(rs.getString("host"))
                .methods(dl(rs.getString("methods")))
                .matchHeaders(dm(rs.getString("match_headers")))
                .matchQueryParams(dm(rs.getString("match_query_params")))
                .priority(rs.getObject("priority", Integer.class))
                .upstreamUrl(rs.getString("upstream_url"))
                .upstreamPath(rs.getString("upstream_path"))
                .stripPrefix(rs.getString("strip_prefix"))
                .upstreamUrls(dl(rs.getString("upstream_urls")))
                .loadBalancingPolicy(rs.getString("load_balancing_policy"))
                .rateLimitRpm(rs.getObject("rate_limit_rpm", Long.class))
                .rateLimitRps(rs.getObject("rate_limit_rps", Long.class))
                .timeoutMs(rs.getObject("timeout_ms", Long.class))
                .retryAttempts(rs.getObject("retry_attempts", Integer.class))
                .retryDelayMs(rs.getObject("retry_delay_ms", Long.class))
                .cbFailureRateThreshold(rs.getObject("cb_failure_rate_threshold", Integer.class))
                .cbWaitDurationSeconds(rs.getObject("cb_wait_duration_seconds", Integer.class))
                .authRequired(rs.getBoolean("auth_required"))
                .requiredRoles(dl(rs.getString("required_roles")))
                .requiredScopes(dl(rs.getString("required_scopes")))
                .corsEnabled(rs.getBoolean("cors_enabled"))
                .tlsRequired(rs.getBoolean("tls_required"))
                .csrfProtection(rs.getBoolean("csrf_protection"))
                .addRequestHeaders(dm(rs.getString("add_request_headers")))
                .addResponseHeaders(dm(rs.getString("add_response_headers")))
                .removeRequestHeaders(dl(rs.getString("remove_request_headers")))
                .policyIds(dl(rs.getString("policy_ids")))
                .active(rs.getBoolean("active"))
                .version(rs.getObject("version", Integer.class))
                .requestsTotal(rs.getObject("requests_total", Long.class))
                .requestsLastHour(rs.getObject("requests_last_hour", Long.class))
                .errorRatePercent(rs.getObject("error_rate_percent", Double.class))
                .avgLatencyMs(rs.getObject("avg_latency_ms", Long.class))
                .lastRequestAt(ti(rs.getString("last_request_at")))
                .publishedAt(ti(rs.getString("published_at")))
                .createdBy(rs.getString("created_by"))
                .createdAt(ti(rs.getString("created_at")))
                .updatedAt(ti(rs.getString("updated_at")))
                .build();
    }

    // ── Helpers ────────────────────────────────────────────────────────
    private <E extends Enum<E>> E se(Class<E> c, String v) {
        if (v == null) return null;
        try { return Enum.valueOf(c, v); } catch (Exception e) { return null; }
    }
    private String n(Object v)         { return v != null ? v.toString() : null; }
    private boolean b(Boolean v)       { return Boolean.TRUE.equals(v); }
    private String ts(Instant v)       { return v != null ? v.toString() : null; }
    private Instant ti(String v) {
        if (v == null) return null;
        try { return Instant.parse(v); } catch (Exception e) { return null; }
    }
    private String serList(List<String> l) {
        if (l == null || l.isEmpty()) return "[]";
        try { return mapper.writeValueAsString(l); } catch (Exception e) { return "[]"; }
    }
    private String serMap(Map<String, String> m) {
        if (m == null || m.isEmpty()) return "{}";
        try { return mapper.writeValueAsString(m); } catch (Exception e) { return "{}"; }
    }
    private List<String> dl(String j) {
        if (j == null) return new ArrayList<>();
        try { return mapper.readValue(j, new TypeReference<List<String>>() {}); }
        catch (Exception e) { return new ArrayList<>(); }
    }
    @SuppressWarnings("unchecked")
    private Map<String, String> dm(String j) {
        if (j == null) return new HashMap<>();
        try { return mapper.readValue(j, new TypeReference<Map<String, String>>() {}); }
        catch (Exception e) { return new HashMap<>(); }
    }
}
