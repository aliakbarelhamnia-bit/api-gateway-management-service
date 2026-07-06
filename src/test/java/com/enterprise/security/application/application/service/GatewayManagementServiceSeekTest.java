package com.enterprise.security.application.application.service;

import com.enterprise.security.application.api.rest.v1.gateway.dto.response.GatewayPolicyCursorResponse;
import com.enterprise.security.application.api.rest.v1.gateway.dto.response.GatewayRouteCursorResponse;
import com.enterprise.security.application.application.engine.GatewayEngine;
import com.enterprise.security.application.domain.port.GatewayPolicyRepository;
import com.enterprise.security.application.domain.port.GatewayRouteRepository;
import com.enterprise.security.application.domain.port.GatewayTrafficStatRepository;
import com.enterprise.security.application.infrastructure.cache.GatewayCache;
import com.enterprise.security.application.infrastructure.kafka.GatewayEventProducer;
import com.enterprise.security.application.infrastructure.metrics.GatewayMetrics;
import com.enterprise.security.gateway.core.validator.RouteValidator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Keyset (seek) list wiring for gateway routes/policies (priority-ordered). */
class GatewayManagementServiceSeekTest {

    private final GatewayRouteRepository routeRepo = mock(GatewayRouteRepository.class);
    private final GatewayPolicyRepository policyRepo = mock(GatewayPolicyRepository.class);

    private final GatewayManagementService service = new GatewayManagementService(
            routeRepo, policyRepo,
            mock(GatewayTrafficStatRepository.class),
            mock(GatewayEngine.class),
            mock(RouteValidator.class),
            mock(GatewayEventProducer.class),
            mock(GatewayCache.class),
            mock(GatewayMetrics.class));

    @Test
    @DisplayName("routes seek maps the keyset page and passes nextCursor/size through")
    void routesSeek() {
        when(routeRepo.findAllKeyset(eq("t1"), eq("c0"), eq(50)))
                .thenReturn(new GatewayRouteRepository.CursorPage(List.of(), "c-next"));
        GatewayRouteCursorResponse out = service.listRoutesSeek("t1", "c0", 50);
        assertThat(out.getRoutes()).isEmpty();
        assertThat(out.getNextCursor()).isEqualTo("c-next");
        assertThat(out.getPageSize()).isEqualTo(50);
    }

    @Test
    @DisplayName("policies seek surfaces a null nextCursor on the last page")
    void policiesSeek() {
        when(policyRepo.findAllKeyset(eq("t1"), eq("c9"), eq(50)))
                .thenReturn(new GatewayPolicyRepository.CursorPage(List.of(), null));
        GatewayPolicyCursorResponse out = service.listPoliciesSeek("t1", "c9", 50);
        assertThat(out.getNextCursor()).isNull();
        assertThat(out.getPageSize()).isEqualTo(50);
    }
}
