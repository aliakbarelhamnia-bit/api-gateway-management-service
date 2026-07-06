package com.enterprise.security.application.infrastructure.resilience;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.function.Supplier;

@Slf4j
@Component
@RequiredArgsConstructor
public class GatewayServiceResilience {

    private final CircuitBreakerRegistry cbRegistry;
    private CircuitBreaker redisCB;
    private CircuitBreaker dbCB;

    @PostConstruct
    void init() {
        redisCB = cbRegistry.circuitBreaker("gateway.redis");
        dbCB    = cbRegistry.circuitBreaker("gateway.db");
        redisCB.getEventPublisher().onStateTransition(e ->
                log.warn("GatewayService Redis CB: {} → {}",
                        e.getStateTransition().getFromState(),
                        e.getStateTransition().getToState()));
        dbCB.getEventPublisher().onStateTransition(e ->
                log.warn("GatewayService DB CB: {} → {}",
                        e.getStateTransition().getFromState(),
                        e.getStateTransition().getToState()));
    }

    public <T> T executeWithRedis(Supplier<T> supplier, Supplier<T> fallback) {
        try {
            return CircuitBreaker.decorateSupplier(redisCB, supplier).get();
        } catch (Exception e) {
            log.debug("GatewayService Redis CB fallback: {}", e.getMessage());
            return fallback.get();
        }
    }

    public <T> T executeWithDb(Supplier<T> supplier, Supplier<T> fallback) {
        try {
            return CircuitBreaker.decorateSupplier(dbCB, supplier).get();
        } catch (Exception e) {
            log.warn("GatewayService DB CB fallback: {}", e.getMessage());
            return fallback.get();
        }
    }
}
