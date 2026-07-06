package com.enterprise.security.application.infrastructure.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class GatewayMetrics {

    private final MeterRegistry registry;

    public void recordRouteCreated(String tenantId) {
        Counter.builder("gateway.routes.created.total").tag("tenant", tenantId).register(registry).increment();
    }

    public void recordRouteUpdated(String tenantId) {
        Counter.builder("gateway.routes.updated.total").tag("tenant", tenantId).register(registry).increment();
    }

    public void recordPolicyCreated(String tenantId) {
        Counter.builder("gateway.policies.created.total").tag("tenant", tenantId).register(registry).increment();
    }

    public void recordStatsQuery(String tenantId) {
        Counter.builder("gateway.stats.queries.total").tag("tenant", tenantId).register(registry).increment();
    }

    public void recordTrafficIngested(String routeId) {
        Counter.builder("gateway.traffic.ingested.total")
                .tag("route", routeId != null ? routeId : "global")
                .register(registry).increment();
    }

    public void recordRouteActivated() {
        Counter.builder("gateway.routes.activated.total").register(registry).increment();
    }

    public void recordRoutingTableReload(String tenantId) {
        Counter.builder("gateway.routing.reloads.total").tag("tenant", tenantId).register(registry).increment();
    }
}
