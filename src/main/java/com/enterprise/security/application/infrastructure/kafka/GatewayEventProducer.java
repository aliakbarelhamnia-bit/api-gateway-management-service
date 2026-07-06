package com.enterprise.security.application.infrastructure.kafka;

import com.enterprise.security.application.domain.model.GatewayPolicy;
import com.enterprise.security.application.domain.model.GatewayRoute;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class GatewayEventProducer {

    private final KafkaTemplate<String, Object> kafka;
    private static final String TOPIC = "security.gateway.route.events";
    private static final String AUDIT = "security.audit.events";

    public void publishRouteCreated(GatewayRoute r) {
        send("GatewayRouteCreatedEvent", r.getTenantId(), Map.of(
                "routeId", r.getId(), "name", r.getName(), "path", r.getPath(), "tenantId", r.getTenantId()));
    }

    public void publishRouteUpdated(GatewayRoute r) {
        send("GatewayRouteUpdatedEvent", r.getTenantId(), Map.of(
                "routeId", r.getId(), "version", r.getVersion(), "tenantId", r.getTenantId()));
    }

    public void publishRouteStatusChanged(GatewayRoute r, String status) {
        send("GatewayRouteStatusEvent", r.getTenantId(), Map.of(
                "routeId", r.getId(), "status", status, "tenantId", r.getTenantId()));
    }

    public void publishRouteDeleted(String routeId, String tenantId) {
        send("GatewayRouteDeletedEvent", tenantId, Map.of("routeId", routeId, "tenantId", tenantId));
    }

    public void publishPolicyCreated(GatewayPolicy p) {
        send("GatewayPolicyCreatedEvent", p.getTenantId(), Map.of(
                "policyId", p.getId(), "type", p.getType().name(), "tenantId", p.getTenantId()));
    }

    public void publishRoutingTableReloaded(String tenantId, int routeCount) {
        send("GatewayRoutingTableReloadedEvent", tenantId, Map.of(
                "routeCount", routeCount, "tenantId", tenantId));
    }

    private void send(String type, String key, Map<String, Object> data) {
        Map<String, Object> event = new HashMap<>(data);
        event.put("type", type);
        event.put("eventId", java.util.UUID.randomUUID().toString());
        event.put("timestamp", Instant.now().toString());
        try {
            kafka.send(TOPIC, key, event);
            kafka.send(AUDIT, key, event);
        } catch (Exception e) {
            log.error("GatewayEventProducer [{}] failed: {}", type, e.getMessage());
        }
    }
}
