package com.enterprise.security.application.infrastructure.persistence;

import com.enterprise.security.application.domain.model.GatewayPolicy;
import com.enterprise.security.application.domain.port.GatewayPolicyRepository;
import com.enterprise.security.kernel.sql.upsert.Upsert;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.*;

@Repository
@RequiredArgsConstructor
public class JdbcGatewayPolicyRepository implements GatewayPolicyRepository {

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    /** Atomic upsert via kernel-sql (replaces racy UPDATE-then-INSERT). Conflict = id PK.
     *  slow_call_rate_threshold/slow_call_duration_ms/minimum_number_of_calls/api_key_header/api_key_source
     *  added to the INSERT (were UPDATE-only) so EXCLUDED carries their update values. version is now bound
     *  (was a hard-coded literal 1 on insert) so EXCLUDED.version is the real value on the update path;
     *  on a genuine first insert it is the aggregate's version (1 for a freshly created policy). */
    private static final String UPSERT_SQL = Upsert.into("gateway_policies")
            .bind("id").bind("tenant_id").bind("name").bind("description").bind("type").bind("scope").bind("priority")
            .bindJsonb("route_ids").bindJsonb("path_patterns").bind("rate_limit").bind("rate_limit_unit")
            .bind("rate_limit_key").bind("burst_capacity").bind("failure_rate_threshold")
            .bind("slow_call_rate_threshold").bind("slow_call_duration_ms")
            .bind("wait_duration_in_open_state").bind("permitted_calls_in_half_open").bind("minimum_number_of_calls")
            .bind("jwt_issuer").bind("jwt_audience").bindJsonb("jwt_required_claims")
            .bindJsonb("required_roles").bindJsonb("required_scopes")
            .bindJsonb("ip_list").bind("ip_list_type").bind("api_key_header").bind("api_key_source")
            .bindJsonb("cors_allowed_origins").bindJsonb("cors_allowed_methods").bindJsonb("cors_allowed_headers")
            .bind("cors_allow_credentials").bind("cors_max_age")
            .bind("cache_ttl_seconds").bindJsonb("cache_vary_headers").bind("cache_by_tenant")
            .bindJsonb("config").bind("active").bind("version").bind("created_by")
            .expr("created_at", "NOW()").expr("updated_at", "NOW()")
            .onConflict("id")
            .doUpdate("name", "description", "type", "scope", "priority", "route_ids", "path_patterns",
                    "rate_limit", "rate_limit_unit", "rate_limit_key", "burst_capacity", "failure_rate_threshold",
                    "slow_call_rate_threshold", "slow_call_duration_ms", "wait_duration_in_open_state",
                    "permitted_calls_in_half_open", "minimum_number_of_calls", "jwt_issuer", "jwt_audience",
                    "jwt_required_claims", "required_roles", "required_scopes", "ip_list", "ip_list_type",
                    "api_key_header", "api_key_source", "cors_allowed_origins", "cors_allowed_methods",
                    "cors_allowed_headers", "cors_allow_credentials", "cors_max_age", "cache_ttl_seconds",
                    "cache_vary_headers", "cache_by_tenant", "config", "active", "version", "updated_at")
            .build();

    @Override
    public GatewayPolicy save(GatewayPolicy p) {
        String routeIds = serList(p.getRouteIds());
        String patterns = serList(p.getPathPatterns());
        String claims   = serList(p.getJwtRequiredClaims());
        String roles    = serList(p.getRequiredRoles());
        String scopes   = serList(p.getRequiredScopes());
        String ipList   = serList(p.getIpList());
        String origins  = serList(p.getCorsAllowedOrigins());
        String methods  = serList(p.getCorsAllowedMethods());
        String headers  = serList(p.getCorsAllowedHeaders());
        String cacheVar = serList(p.getCacheVaryHeaders());
        String config   = serObjMap(p.getConfig());

        jdbc.update(UPSERT_SQL,
                p.getId(), p.getTenantId(), p.getName(), p.getDescription(),
                n(p.getType()), n(p.getScope()), p.getPriority(),
                routeIds, patterns, p.getRateLimit(), p.getRateLimitUnit(), p.getRateLimitKey(), p.getBurstCapacity(),
                p.getFailureRateThreshold(), p.getSlowCallRateThreshold(), p.getSlowCallDurationMs(),
                p.getWaitDurationInOpenState(), p.getPermittedCallsInHalfOpen(), p.getMinimumNumberOfCalls(),
                p.getJwtIssuer(), p.getJwtAudience(), claims, roles, scopes,
                ipList, p.getIpListType(), p.getApiKeyHeader(), p.getApiKeySource(),
                origins, methods, headers, b(p.getCorsAllowCredentials()), p.getCorsMaxAge(),
                p.getCacheTtlSeconds(), cacheVar, b(p.getCacheByTenant()),
                config, b(p.getActive()), p.getVersion(), p.getCreatedBy());
        return p;
    }

    @Override public Optional<GatewayPolicy> findById(String id, String t) {
        try { return Optional.ofNullable(jdbc.queryForObject(
                "SELECT * FROM gateway_policies WHERE id=? AND tenant_id=?", this::map, id, t));
        } catch (Exception e) { return Optional.empty(); }
    }

    @Override public Optional<GatewayPolicy> findByName(String name, String t) {
        try { List<GatewayPolicy> l = jdbc.query(
                "SELECT * FROM gateway_policies WHERE name=? AND tenant_id=? LIMIT 1", this::map, name, t);
            return l.isEmpty() ? Optional.empty() : Optional.of(l.get(0));
        } catch (Exception e) { return Optional.empty(); }
    }

    @Override public List<GatewayPolicy> findAll(String t, int lim, int off) {
        return jdbc.query("SELECT * FROM gateway_policies WHERE tenant_id=? ORDER BY priority ASC LIMIT ? OFFSET ?",
                this::map, t, lim, off);
    }

    /** Keyset (seek) variant of {@link #findAll} — constant-cost deep pages, no OFFSET. */
    @Override
    public CursorPage findAllKeyset(
            String t, String cursor, int size) {
        var __p = com.enterprise.security.kernel.sql.pagination.KeysetQuery.page(jdbc,
                "SELECT * FROM gateway_policies WHERE tenant_id=?", java.util.List.of(t),
                "priority", false, size, cursor, this::map, GatewayPolicy::getPriority, GatewayPolicy::getId);
        return new CursorPage(__p.rows(), __p.nextCursor());
    }

    @Override public List<GatewayPolicy> findActive(String t) {
        return jdbc.query("SELECT * FROM gateway_policies WHERE tenant_id=? AND active=TRUE ORDER BY priority ASC",
                this::map, t);
    }

    @Override public List<GatewayPolicy> findByType(GatewayPolicy.PolicyType type, String t) {
        return jdbc.query("SELECT * FROM gateway_policies WHERE tenant_id=? AND type=? ORDER BY priority ASC",
                this::map, t, type.name());
    }

    @Override public List<GatewayPolicy> findByRouteId(String routeId, String t) {
        return jdbc.query("SELECT * FROM gateway_policies WHERE tenant_id=? AND route_ids @> ?::jsonb ORDER BY priority ASC",
                this::map, t, "[\"" + routeId + "\"]");
    }

    @Override public void delete(String id, String t) {
        jdbc.update("DELETE FROM gateway_policies WHERE id=? AND tenant_id=?", id, t);
    }

    @Override public boolean existsByName(String name, String t) {
        Integer c = jdbc.queryForObject("SELECT COUNT(*) FROM gateway_policies WHERE name=? AND tenant_id=?",
                Integer.class, name, t);
        return c != null && c > 0;
    }

    @Override public long countTotal(String t) {
        Long c = jdbc.queryForObject("SELECT COUNT(*) FROM gateway_policies WHERE tenant_id=?", Long.class, t);
        return c != null ? c : 0L;
    }

    @Override public long countByType(GatewayPolicy.PolicyType type, String t) {
        Long c = jdbc.queryForObject("SELECT COUNT(*) FROM gateway_policies WHERE tenant_id=? AND type=?",
                Long.class, t, type.name());
        return c != null ? c : 0L;
    }

    private GatewayPolicy map(ResultSet rs, int rn) throws SQLException {
        return GatewayPolicy.builder()
                .id(rs.getString("id")).tenantId(rs.getString("tenant_id"))
                .name(rs.getString("name")).description(rs.getString("description"))
                .type(se(GatewayPolicy.PolicyType.class, rs.getString("type")))
                .scope(se(GatewayPolicy.PolicyScope.class, rs.getString("scope")))
                .priority(rs.getObject("priority", Integer.class))
                .routeIds(dl(rs.getString("route_ids")))
                .pathPatterns(dl(rs.getString("path_patterns")))
                .rateLimit(rs.getObject("rate_limit", Long.class))
                .rateLimitUnit(rs.getString("rate_limit_unit"))
                .rateLimitKey(rs.getString("rate_limit_key"))
                .burstCapacity(rs.getObject("burst_capacity", Long.class))
                .failureRateThreshold(rs.getObject("failure_rate_threshold", Integer.class))
                .waitDurationInOpenState(rs.getObject("wait_duration_in_open_state", Integer.class))
                .permittedCallsInHalfOpen(rs.getObject("permitted_calls_in_half_open", Integer.class))
                .jwtIssuer(rs.getString("jwt_issuer")).jwtAudience(rs.getString("jwt_audience"))
                .jwtRequiredClaims(dl(rs.getString("jwt_required_claims")))
                .requiredRoles(dl(rs.getString("required_roles")))
                .requiredScopes(dl(rs.getString("required_scopes")))
                .ipList(dl(rs.getString("ip_list"))).ipListType(rs.getString("ip_list_type"))
                .apiKeyHeader(rs.getString("api_key_header"))
                .apiKeySource(rs.getString("api_key_source"))
                .corsAllowedOrigins(dl(rs.getString("cors_allowed_origins")))
                .corsAllowedMethods(dl(rs.getString("cors_allowed_methods")))
                .corsAllowedHeaders(dl(rs.getString("cors_allowed_headers")))
                .corsAllowCredentials(rs.getBoolean("cors_allow_credentials"))
                .corsMaxAge(rs.getObject("cors_max_age", Long.class))
                .cacheTtlSeconds(rs.getObject("cache_ttl_seconds", Long.class))
                .cacheVaryHeaders(dl(rs.getString("cache_vary_headers")))
                .cacheByTenant(rs.getBoolean("cache_by_tenant"))
                .config(dObjMap(rs.getString("config")))
                .active(rs.getBoolean("active"))
                .version(rs.getObject("version", Integer.class))
                .createdBy(rs.getString("created_by"))
                .createdAt(ti(rs.getString("created_at")))
                .updatedAt(ti(rs.getString("updated_at")))
                .build();
    }

    private <E extends Enum<E>> E se(Class<E> c, String v) {
        if (v == null) return null; try { return Enum.valueOf(c, v); } catch (Exception e) { return null; }
    }
    private String n(Object v) { return v != null ? v.toString() : null; }
    private boolean b(Boolean v) { return Boolean.TRUE.equals(v); }
    private Instant ti(String v) {
        if (v == null) return null; try { return Instant.parse(v); } catch (Exception e) { return null; }
    }
    private String serList(List<String> l) {
        if (l == null || l.isEmpty()) return "[]";
        try { return mapper.writeValueAsString(l); } catch (Exception e) { return "[]"; }
    }
    private String serObjMap(Map<String, Object> m) {
        if (m == null || m.isEmpty()) return "{}";
        try { return mapper.writeValueAsString(m); } catch (Exception e) { return "{}"; }
    }
    private List<String> dl(String j) {
        if (j == null) return new ArrayList<>();
        try { return mapper.readValue(j, new TypeReference<List<String>>() {}); }
        catch (Exception e) { return new ArrayList<>(); }
    }
    @SuppressWarnings("unchecked")
    private Map<String, Object> dObjMap(String j) {
        if (j == null) return new HashMap<>();
        try { return mapper.readValue(j, new TypeReference<Map<String, Object>>() {}); }
        catch (Exception e) { return new HashMap<>(); }
    }
}
