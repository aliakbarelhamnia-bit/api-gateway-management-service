package com.enterprise.security.application.api;

import com.enterprise.security.kernel.testing.EnabledIfDockerAvailable;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * GatewayControllerIT — Integration tests for all 20 Gateway endpoints.
 * Tests the complete stack: Controller → Service → Engine → JDBC → PostgreSQL.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@EnabledIfDockerAvailable
@Testcontainers
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@DisplayName("API Gateway Management Controller Integration Tests")
class GatewayControllerIT {

    @Container
    static PostgreSQLContainer<?> pg = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("gateway_db").withUsername("gateway_user").withPassword("gateway_pass");

    @Container
    static KafkaContainer kafka = new KafkaContainer(DockerImageName.parse("confluentinc/cp-kafka:7.6.0"));

    @Container @SuppressWarnings("resource")
    static GenericContainer<?> redis = new GenericContainer<>("redis:7.2-alpine").withExposedPorts(6379);

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url",      pg::getJdbcUrl);
        r.add("spring.datasource.username", pg::getUsername);
        r.add("spring.datasource.password", pg::getPassword);
        r.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
        r.add("spring.data.redis.host",     redis::getHost);
        r.add("spring.data.redis.port",     () -> redis.getMappedPort(6379));
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;

    private static final String TENANT = "tenant-gw-it-001";
    private static final MediaType JSON = MediaType.APPLICATION_JSON;

    private static String createdRouteId;
    private static String createdPolicyId;

    // ── GW-001: Create Route ───────────────────────────────────────────
    @Test @Order(1) @DisplayName("GW-001: POST /api/v1/gateway/routes → 201")
    void createRoute() throws Exception {
        var body = Map.of(
                "name",         "Users API v1",
                "path",         "/api/v1/users/**",
                "upstreamUrl",  "http://10.0.0.5:8082",
                "routeType",    "PROXY",
                "authRequired", true,
                "timeoutMs",    30000,
                "priority",     10
        );
        var result = mvc.perform(post("/api/v1/gateway/routes")
                        .contentType(JSON)
                        .header("X-Tenant-Id", TENANT)
                        .content(mapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").exists())
                .andExpect(jsonPath("$.data.name").value("Users API v1"))
                .andExpect(jsonPath("$.data.path").value("/api/v1/users/**"))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.active").value(false))
                .andExpect(jsonPath("$.data.authRequired").value(true))
                .andReturn();
        createdRouteId = mapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("id").asText();
    }

    // ── GW-002: Get Route ──────────────────────────────────────────────
    @Test @Order(2) @DisplayName("GW-002: GET /api/v1/gateway/routes/{id} → 200")
    void getRoute() throws Exception {
        mvc.perform(get("/api/v1/gateway/routes/" + createdRouteId)
                        .header("X-Tenant-Id", TENANT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(createdRouteId))
                .andExpect(jsonPath("$.data.name").value("Users API v1"))
                .andExpect(jsonPath("$.data.version").value(1));
    }

    // ── GW-003: Replace Route ──────────────────────────────────────────
    @Test @Order(3) @DisplayName("GW-003: PUT /api/v1/gateway/routes/{id} → 200")
    void replaceRoute() throws Exception {
        var body = Map.of(
                "name",        "Users API v1",
                "path",        "/api/v1/users/**",
                "upstreamUrl", "http://10.0.0.5:8082",
                "timeoutMs",   15000,
                "priority",    5
        );
        mvc.perform(put("/api/v1/gateway/routes/" + createdRouteId)
                        .contentType(JSON)
                        .header("X-Tenant-Id", TENANT)
                        .content(mapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.timeoutMs").value(15000))
                .andExpect(jsonPath("$.data.priority").value(5))
                .andExpect(jsonPath("$.data.version").value(2));
    }

    // ── GW-004: Patch Route ────────────────────────────────────────────
    @Test @Order(4) @DisplayName("GW-004: PATCH /api/v1/gateway/routes/{id} → 200")
    void patchRoute() throws Exception {
        var body = Map.of("rateLimitRpm", 1000, "corsEnabled", true);
        mvc.perform(patch("/api/v1/gateway/routes/" + createdRouteId)
                        .contentType(JSON)
                        .header("X-Tenant-Id", TENANT)
                        .content(mapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rateLimitRpm").value(1000))
                .andExpect(jsonPath("$.data.corsEnabled").value(true));
    }

    // ── GW-005a: Activate Route ────────────────────────────────────────
    @Test @Order(5) @DisplayName("GW-005a: POST /api/v1/gateway/routes/{id}/activate → 200")
    void activateRoute() throws Exception {
        mvc.perform(post("/api/v1/gateway/routes/" + createdRouteId + "/activate")
                        .header("X-Tenant-Id", TENANT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.active").value(true));
    }

    // ── GW-007: List Routes ────────────────────────────────────────────
    @Test @Order(6) @DisplayName("GW-007: GET /api/v1/gateway/routes → 200 list")
    void listRoutes() throws Exception {
        mvc.perform(get("/api/v1/gateway/routes")
                        .header("X-Tenant-Id", TENANT)
                        .param("page", "0").param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data.length()").value(org.hamcrest.Matchers.greaterThan(0)));
    }

    // ── GW-007: List with status filter ───────────────────────────────
    @Test @Order(7) @DisplayName("GW-007: List routes filtered by ACTIVE status")
    void listRoutes_activeFilter() throws Exception {
        mvc.perform(get("/api/v1/gateway/routes")
                        .header("X-Tenant-Id", TENANT)
                        .param("status", "ACTIVE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray());
    }

    // ── GW-008: Create Policy ──────────────────────────────────────────
    @Test @Order(8) @DisplayName("GW-008: POST /api/v1/gateway/policies → 201")
    void createPolicy() throws Exception {
        var body = Map.of(
                "name",           "Rate Limit Policy",
                "policyType",     "RATE_LIMIT",
                "scope",          "ROUTE",
                "priority",       10,
                "rateLimit",      1000,
                "rateLimitUnit",  "MINUTE",
                "rateLimitKey",   "TENANT",
                "burstCapacity",  2000,
                "routeIds",       List.of(createdRouteId)
        );
        var result = mvc.perform(post("/api/v1/gateway/policies")
                        .contentType(JSON)
                        .header("X-Tenant-Id", TENANT)
                        .content(mapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").exists())
                .andExpect(jsonPath("$.data.policyType").value("RATE_LIMIT"))
                .andExpect(jsonPath("$.data.rateLimit").value(1000))
                .andReturn();
        createdPolicyId = mapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("id").asText();
    }

    // ── GW-009: Get Policy ─────────────────────────────────────────────
    @Test @Order(9) @DisplayName("GW-009: GET /api/v1/gateway/policies/{id} → 200")
    void getPolicy() throws Exception {
        mvc.perform(get("/api/v1/gateway/policies/" + createdPolicyId)
                        .header("X-Tenant-Id", TENANT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(createdPolicyId))
                .andExpect(jsonPath("$.data.name").value("Rate Limit Policy"));
    }

    // ── GW-010: Update Policy ──────────────────────────────────────────
    @Test @Order(10) @DisplayName("GW-010: PATCH /api/v1/gateway/policies/{id} → 200")
    void updatePolicy() throws Exception {
        var body = Map.of("rateLimit", 5000, "burstCapacity", 10000);
        mvc.perform(patch("/api/v1/gateway/policies/" + createdPolicyId)
                        .contentType(JSON)
                        .header("X-Tenant-Id", TENANT)
                        .content(mapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rateLimit").value(5000));
    }

    // ── GW-012: Attach Policy ──────────────────────────────────────────
    @Test @Order(11) @DisplayName("GW-012: POST /api/v1/gateway/policies/{id}/attach → 200")
    void attachPolicy() throws Exception {
        var body = Map.of("routeIds", List.of(createdRouteId));
        mvc.perform(post("/api/v1/gateway/policies/" + createdPolicyId + "/attach")
                        .contentType(JSON)
                        .header("X-Tenant-Id", TENANT)
                        .content(mapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.policyId").value(createdPolicyId));
    }

    // ── GW-013: Traffic Stats ──────────────────────────────────────────
    @Test @Order(12) @DisplayName("GW-013: GET /api/v1/gateway/traffic/stats → 200")
    void getTrafficStats() throws Exception {
        mvc.perform(get("/api/v1/gateway/traffic/stats")
                        .header("X-Tenant-Id", TENANT)
                        .param("window", "LAST_HOUR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalRequests").isNumber())
                .andExpect(jsonPath("$.data.window").value("LAST_HOUR"));
    }

    // ── GW-014: Gateway Health ─────────────────────────────────────────
    @Test @Order(13) @DisplayName("GW-014: GET /api/v1/gateway/health → 200")
    void getGatewayHealth() throws Exception {
        mvc.perform(get("/api/v1/gateway/health").header("X-Tenant-Id", TENANT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalRoutes").isNumber())
                .andExpect(jsonPath("$.data.activeRoutes").isNumber());
    }

    // ── GW-015: Ingest Traffic ─────────────────────────────────────────
    @Test @Order(14) @DisplayName("GW-015: POST /api/v1/gateway/traffic/ingest → 202")
    void ingestTrafficStats() throws Exception {
        var body = Map.of(
                "routeId",       createdRouteId,
                "routeName",     "Users API v1",
                "requestCount",  100,
                "successCount",  95,
                "clientErrors",  3,
                "serverErrors",  2,
                "latencyAvgMs",  45.5,
                "latencyP99Ms",  120.0,
                "windowSize",    "MINUTE"
        );
        mvc.perform(post("/api/v1/gateway/traffic/ingest")
                        .contentType(JSON)
                        .header("X-Tenant-Id", TENANT)
                        .content(mapper.writeValueAsString(body)))
                .andExpect(status().isAccepted());
    }

    // ── GW-016: Reload Routes ──────────────────────────────────────────
    @Test @Order(15) @DisplayName("GW-016: POST /api/v1/gateway/routes/reload → 200")
    void reloadRoutes() throws Exception {
        mvc.perform(post("/api/v1/gateway/routes/reload").header("X-Tenant-Id", TENANT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tenantId").value(TENANT))
                .andExpect(jsonPath("$.data.routeCount").isNumber());
    }

    // ── GW-017: Internal resolve ───────────────────────────────────────
    @Test @Order(16) @DisplayName("GW-017: POST /internal/gateway/resolve → resolves active route")
    void resolveRoute() throws Exception {
        mvc.perform(post("/internal/gateway/resolve")
                        .header("X-Tenant-Id", TENANT)
                        .param("path", "/api/v1/users/123")
                        .param("method", "GET"))
                .andExpect(status().isOk());
    }

    // ── GW-018: List Policies ──────────────────────────────────────────
    @Test @Order(17) @DisplayName("GW-018: GET /api/v1/gateway/policies → 200 list")
    void listPolicies() throws Exception {
        mvc.perform(get("/api/v1/gateway/policies")
                        .header("X-Tenant-Id", TENANT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray());
    }

    // ── GW-019: Stats ──────────────────────────────────────────────────
    @Test @Order(18) @DisplayName("GW-019: GET /api/v1/gateway/stats → 200")
    void getStats() throws Exception {
        mvc.perform(get("/api/v1/gateway/stats").header("X-Tenant-Id", TENANT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalRoutes").isNumber())
                .andExpect(jsonPath("$.data.totalPolicies").isNumber());
    }

    // ── GW-001: Conflict on duplicate name ────────────────────────────
    @Test @Order(19) @DisplayName("GW-001: Duplicate route name → 409")
    void createRoute_conflict() throws Exception {
        var body = Map.of(
                "name",        "Users API v1",  // same name
                "path",        "/api/v2/users/**",
                "upstreamUrl", "http://10.0.0.5:8082"
        );
        mvc.perform(post("/api/v1/gateway/routes")
                        .contentType(JSON)
                        .header("X-Tenant-Id", TENANT)
                        .content(mapper.writeValueAsString(body)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GW_409"));
    }

    // ── GW-002: Not found ──────────────────────────────────────────────
    @Test @Order(20) @DisplayName("GW-002: Route not found → 404")
    void getRoute_notFound() throws Exception {
        mvc.perform(get("/api/v1/gateway/routes/non-existent-id")
                        .header("X-Tenant-Id", TENANT))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("GW_404"));
    }

    // ── GW-005b + GW-006: Deactivate and delete ───────────────────────
    @Test @Order(21) @DisplayName("GW-005b: Deactivate → GW-006: Delete route")
    void deactivateAndDelete() throws Exception {
        // Deactivate
        mvc.perform(post("/api/v1/gateway/routes/" + createdRouteId + "/deactivate")
                        .header("X-Tenant-Id", TENANT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(false));

        // GW-011: Delete policy first
        mvc.perform(delete("/api/v1/gateway/policies/" + createdPolicyId)
                        .header("X-Tenant-Id", TENANT))
                .andExpect(status().isNoContent());

        // GW-006: Delete route
        mvc.perform(delete("/api/v1/gateway/routes/" + createdRouteId)
                        .header("X-Tenant-Id", TENANT))
                .andExpect(status().isNoContent());

        // Verify deleted
        mvc.perform(get("/api/v1/gateway/routes/" + createdRouteId)
                        .header("X-Tenant-Id", TENANT))
                .andExpect(status().isNotFound());
    }
}
