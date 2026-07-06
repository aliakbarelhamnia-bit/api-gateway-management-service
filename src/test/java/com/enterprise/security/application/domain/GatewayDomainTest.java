package com.enterprise.security.application.domain;

import com.enterprise.security.application.domain.model.*;
import com.enterprise.security.gateway.core.dto.*;
import com.enterprise.security.gateway.core.validator.RouteValidator;
import org.junit.jupiter.api.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;

/**
 * GatewayDomainTest — pure unit tests for gateway domain models and core logic.
 * No Spring context.
 */
@DisplayName("API Gateway Management Domain Unit Tests")
class GatewayDomainTest {

    private RouteValidator routeValidator;

    @BeforeEach void setUp() { routeValidator = new RouteValidator(); }

    // ── GatewayRoute domain tests ──────────────────────────────────────

    @Test @DisplayName("GatewayRoute.create — correct defaults")
    void route_create() {
        GatewayRoute r = GatewayRoute.create("t1", "Users API", "/api/v1/users/**",
                "http://10.0.0.5:8082", GatewayRoute.RouteType.PROXY, "admin");
        assertThat(r.getId()).isNotNull();
        assertThat(r.getName()).isEqualTo("Users API");
        assertThat(r.getPath()).isEqualTo("/api/v1/users/**");
        assertThat(r.getStatus()).isEqualTo(GatewayRoute.RouteStatus.DRAFT);
        assertThat(r.getActive()).isFalse();      // DRAFT = not active
        assertThat(r.getAuthRequired()).isTrue(); // secure by default
        assertThat(r.getTlsRequired()).isTrue();  // TLS by default
        assertThat(r.getVersion()).isEqualTo(1);
        assertThat(r.getPriority()).isEqualTo(100);
        assertThat(r.getTimeoutMs()).isEqualTo(30_000L);
    }

    @Test @DisplayName("GatewayRoute.activate — DRAFT → ACTIVE, active=true")
    void route_activate() {
        GatewayRoute r = GatewayRoute.create("t1", "API", "/api/**",
                "http://10.0.0.5:8080", GatewayRoute.RouteType.PROXY, "admin");
        assertThat(r.isActive()).isFalse();
        r.activate();
        assertThat(r.getStatus()).isEqualTo(GatewayRoute.RouteStatus.ACTIVE);
        assertThat(r.getActive()).isTrue();
        assertThat(r.isActive()).isTrue();
        assertThat(r.getPublishedAt()).isNotNull();
    }

    @Test @DisplayName("GatewayRoute.suspend — ACTIVE → SUSPENDED, active=false")
    void route_suspend() {
        GatewayRoute r = GatewayRoute.create("t1", "API", "/api/**",
                "http://10.0.0.5:8080", GatewayRoute.RouteType.PROXY, "admin");
        r.activate();
        assertThat(r.isActive()).isTrue();
        r.suspend();
        assertThat(r.getStatus()).isEqualTo(GatewayRoute.RouteStatus.SUSPENDED);
        assertThat(r.isActive()).isFalse();
    }

    @Test @DisplayName("GatewayRoute.bumpVersion — increments version")
    void route_bumpVersion() {
        GatewayRoute r = GatewayRoute.create("t1", "API", "/api/**",
                "http://10.0.0.5:8080", GatewayRoute.RouteType.PROXY, "admin");
        assertThat(r.getVersion()).isEqualTo(1);
        r.bumpVersion();
        assertThat(r.getVersion()).isEqualTo(2);
        r.bumpVersion();
        assertThat(r.getVersion()).isEqualTo(3);
    }

    @Test @DisplayName("GatewayRoute.hasRateLimit — true when set")
    void route_hasRateLimit() {
        GatewayRoute r = GatewayRoute.create("t1", "API", "/api/**",
                "http://10.0.0.5:8080", GatewayRoute.RouteType.PROXY, "admin");
        assertThat(r.hasRateLimit()).isFalse();
        r.setRateLimitRpm(1000L);
        assertThat(r.hasRateLimit()).isTrue();
    }

    @Test @DisplayName("GatewayRoute.recordRequest — updates stats")
    void route_recordRequest() {
        GatewayRoute r = GatewayRoute.create("t1", "API", "/api/**",
                "http://10.0.0.5:8080", GatewayRoute.RouteType.PROXY, "admin");
        r.recordRequest(true, 50L);
        assertThat(r.getRequestsTotal()).isEqualTo(1L);
        assertThat(r.getAvgLatencyMs()).isEqualTo(50L);
        assertThat(r.getLastRequestAt()).isNotNull();
    }

    // ── GatewayPolicy domain tests ─────────────────────────────────────

    @Test @DisplayName("GatewayPolicy.create — RATE_LIMIT defaults")
    void policy_create_rateLimit() {
        GatewayPolicy p = GatewayPolicy.create("t1", "Default RL",
                GatewayPolicy.PolicyType.RATE_LIMIT, GatewayPolicy.PolicyScope.GLOBAL, "admin");
        assertThat(p.getId()).isNotNull();
        assertThat(p.getType()).isEqualTo(GatewayPolicy.PolicyType.RATE_LIMIT);
        assertThat(p.getScope()).isEqualTo(GatewayPolicy.PolicyScope.GLOBAL);
        assertThat(p.getActive()).isTrue();
        assertThat(p.getVersion()).isEqualTo(1);
        assertThat(p.isRateLimitPolicy()).isTrue();
    }

    @Test @DisplayName("GatewayPolicy.create — JWT_VALIDATION type checks")
    void policy_create_jwt() {
        GatewayPolicy p = GatewayPolicy.create("t1", "JWT Policy",
                GatewayPolicy.PolicyType.JWT_VALIDATION, GatewayPolicy.PolicyScope.ROUTE, "admin");
        assertThat(p.isAuthPolicy()).isTrue();
        assertThat(p.isRateLimitPolicy()).isFalse();
        assertThat(p.isCircuitBreakerPolicy()).isFalse();
    }

    @Test @DisplayName("GatewayPolicy.create — CIRCUIT_BREAKER type checks")
    void policy_create_cb() {
        GatewayPolicy p = GatewayPolicy.create("t1", "CB Policy",
                GatewayPolicy.PolicyType.CIRCUIT_BREAKER, GatewayPolicy.PolicyScope.ROUTE, "admin");
        assertThat(p.isCircuitBreakerPolicy()).isTrue();
        assertThat(p.isIpFilterPolicy()).isFalse();
    }

    @Test @DisplayName("GatewayPolicy.create — IP_ALLOWLIST type checks")
    void policy_create_ip() {
        GatewayPolicy p = GatewayPolicy.create("t1", "IP Allowlist",
                GatewayPolicy.PolicyType.IP_ALLOWLIST, GatewayPolicy.PolicyScope.ROUTE, "admin");
        assertThat(p.isIpFilterPolicy()).isTrue();
    }

    @Test @DisplayName("GatewayPolicy.bumpVersion")
    void policy_bumpVersion() {
        GatewayPolicy p = GatewayPolicy.create("t1", "P",
                GatewayPolicy.PolicyType.CORS, GatewayPolicy.PolicyScope.ROUTE, "admin");
        p.bumpVersion();
        assertThat(p.getVersion()).isEqualTo(2);
    }

    // ── GatewayTrafficStat tests ────────────────────────────────────────

    @Test @DisplayName("GatewayTrafficStat.create — zero counters")
    void trafficStat_create() {
        GatewayTrafficStat s = GatewayTrafficStat.create("t1", "route-001", "Users API", "MINUTE");
        assertThat(s.getId()).isNotNull();
        assertThat(s.getRequestCount()).isEqualTo(0L);
        assertThat(s.getWindowSize()).isEqualTo("MINUTE");
    }

    @Test @DisplayName("GatewayTrafficStat.errorRatePercent — calculates correctly")
    void trafficStat_errorRate() {
        GatewayTrafficStat s = GatewayTrafficStat.builder()
                .id("s1").tenantId("t1").routeId("r1")
                .requestCount(100L).successCount(90L)
                .clientErrors(5L).serverErrors(5L)
                .bucketStart(Instant.now())
                .build();
        assertThat(s.errorRatePercent()).isEqualTo(10.0);
    }

    @Test @DisplayName("GatewayTrafficStat.errorRatePercent — zero requests")
    void trafficStat_errorRate_zero() {
        GatewayTrafficStat s = GatewayTrafficStat.create("t1", "r1", "Route", "MINUTE");
        assertThat(s.errorRatePercent()).isEqualTo(0.0);
    }

    // ── RouteValidator tests (gateway-core) ────────────────────────────

    @Test @DisplayName("RouteValidator.validateForCreate — valid request returns empty list")
    void validator_validCreate() {
        GatewayRouteRequest req = GatewayRouteRequest.builder()
                .name("Users API v2").path("/api/v1/users/**")
                .upstreamUrl("http://10.0.0.5:8082")
                .tenantId("tenant-001").operation("CREATE").build();
        List<String> errors = routeValidator.validateForCreate(req);
        assertThat(errors).isEmpty();
    }

    @Test @DisplayName("RouteValidator.validateForCreate — missing name fails")
    void validator_missingName() {
        GatewayRouteRequest req = GatewayRouteRequest.builder()
                .path("/api/**").upstreamUrl("http://10.0.0.5:8080")
                .tenantId("t1").operation("CREATE").build();
        List<String> errors = routeValidator.validateForCreate(req);
        assertThat(errors).anyMatch(e -> e.contains("name"));
    }

    @Test @DisplayName("RouteValidator.validateForCreate — path not starting with / fails")
    void validator_invalidPath() {
        GatewayRouteRequest req = GatewayRouteRequest.builder()
                .name("API").path("api/v1/**")  // missing leading /
                .upstreamUrl("http://10.0.0.5:8080")
                .tenantId("t1").operation("CREATE").build();
        List<String> errors = routeValidator.validateForCreate(req);
        assertThat(errors).anyMatch(e -> e.contains("path"));
    }

    @Test @DisplayName("RouteValidator.validateForCreate — invalid upstreamUrl fails")
    void validator_invalidUpstream() {
        GatewayRouteRequest req = GatewayRouteRequest.builder()
                .name("API").path("/api/**")
                .upstreamUrl("not-a-url")  // invalid
                .tenantId("t1").operation("CREATE").build();
        List<String> errors = routeValidator.validateForCreate(req);
        assertThat(errors).anyMatch(e -> e.contains("upstreamUrl"));
    }

    @Test @DisplayName("RouteValidator.validateForCreate — invalid timeout fails")
    void validator_invalidTimeout() {
        GatewayRouteRequest req = GatewayRouteRequest.builder()
                .name("API").path("/api/**")
                .upstreamUrl("http://10.0.0.5:8080")
                .timeoutMs(200_000L)  // too high
                .tenantId("t1").operation("CREATE").build();
        List<String> errors = routeValidator.validateForCreate(req);
        assertThat(errors).anyMatch(e -> e.contains("timeoutMs"));
    }

    @Test @DisplayName("RouteValidator.validateForCreate — invalid HTTP method fails")
    void validator_invalidMethod() {
        GatewayRouteRequest req = GatewayRouteRequest.builder()
                .name("API").path("/api/**")
                .upstreamUrl("http://10.0.0.5:8080")
                .methods(List.of("GET", "INVALID_VERB"))
                .tenantId("t1").operation("CREATE").build();
        List<String> errors = routeValidator.validateForCreate(req);
        assertThat(errors).anyMatch(e -> e.contains("INVALID_VERB"));
    }

    @Test @DisplayName("RouteValidator.validateForCreate — rate limit must be positive")
    void validator_negativeLimitFails() {
        GatewayRouteRequest req = GatewayRouteRequest.builder()
                .name("API").path("/api/**")
                .upstreamUrl("http://10.0.0.5:8080")
                .rateLimitRpm(-100L)
                .tenantId("t1").operation("CREATE").build();
        List<String> errors = routeValidator.validateForCreate(req);
        assertThat(errors).anyMatch(e -> e.contains("rateLimitRpm"));
    }

    @Test @DisplayName("RouteValidator.validateForUpdate — routeId required")
    void validator_updateMissingId() {
        GatewayRouteRequest req = GatewayRouteRequest.builder()
                .tenantId("t1").operation("UPDATE").build();  // no routeId
        List<String> errors = routeValidator.validateForUpdate(req);
        assertThat(errors).anyMatch(e -> e.contains("routeId"));
    }

    // ── gateway-core DTOs tests ────────────────────────────────────────

    @Test @DisplayName("GatewayRouteResponse.conservative — fallback response")
    void routeResponse_conservative() {
        GatewayRouteResponse resp = GatewayRouteResponse.conservative();
        assertThat(resp.isSuccess()).isFalse();
        assertThat(resp.isTimedOut()).isTrue();
        assertThat(resp.getError()).isEqualTo("service_unavailable");
    }

    @Test @DisplayName("GatewayRouteResponse.notFound — not found response")
    void routeResponse_notFound() {
        GatewayRouteResponse resp = GatewayRouteResponse.notFound("route-999");
        assertThat(resp.isSuccess()).isFalse();
        assertThat(resp.isTimedOut()).isFalse();
        assertThat(resp.getError()).contains("route-999");
    }

    @Test @DisplayName("GatewayPolicyResponse.conservative — fallback response")
    void policyResponse_conservative() {
        GatewayPolicyResponse resp = GatewayPolicyResponse.conservative();
        assertThat(resp.isSuccess()).isFalse();
        assertThat(resp.isTimedOut()).isTrue();
    }

    @Test @DisplayName("GatewayTrafficResponse.computedErrorRate — calculates from counts")
    void trafficResponse_errorRate() {
        GatewayTrafficResponse resp = GatewayTrafficResponse.builder()
                .totalRequests(100L).clientErrors(5L).serverErrors(5L)
                .timedOut(false).build();
        assertThat(resp.computedErrorRate()).isEqualTo(10.0);
    }

    @Test @DisplayName("GatewayRoute core domain — full round-trip")
    void coreRoute_roundTrip() {
        com.enterprise.security.gateway.core.domain.GatewayRoute coreRoute =
                com.enterprise.security.gateway.core.domain.GatewayRoute.builder()
                        .correlationId("corr-001").tenantId("t1").userId("u1")
                        .id("r-001").name("Users API").path("/api/v1/users/**")
                        .upstreamUrl("http://10.0.0.5:8082")
                        .authRequired(true).corsEnabled(false)
                        .rateLimitRpm(1000L)
                        .active(true)
                        .createdAt(Instant.now())
                        .build();
        assertThat(coreRoute.getCorrelationId()).isEqualTo("corr-001");
        assertThat(coreRoute.getTenantId()).isEqualTo("t1");
        assertThat(coreRoute.hasRateLimit()).isTrue();
    }

    @Test @DisplayName("GatewayPolicy core domain — policy types")
    void corePolicy_types() {
        com.enterprise.security.gateway.core.domain.GatewayPolicy p =
                com.enterprise.security.gateway.core.domain.GatewayPolicy.builder()
                        .correlationId("c-001").tenantId("t1")
                        .id("p-001").name("RL Policy")
                        .policyType("RATE_LIMIT").scope("GLOBAL")
                        .rateLimit(10000L).rateLimitUnit("MINUTE").rateLimitKey("TENANT")
                        .active(true).build();
        assertThat(p.getPolicyType()).isEqualTo("RATE_LIMIT");
        assertThat(p.getRateLimit()).isEqualTo(10000L);
    }
}
