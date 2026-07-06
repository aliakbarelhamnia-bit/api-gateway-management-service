package com.enterprise.security.application.config;

import com.enterprise.security.gateway.core.validator.RouteValidator;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class ResilienceConfig {

    @Bean
    public RouteValidator routeValidator() {
        return new RouteValidator();
    }

    @Bean
    public CircuitBreakerRegistry circuitBreakerRegistry() {
        // fast profile — Redis/Cache (50% threshold, 10s wait)
        CircuitBreakerConfig fastConfig = CircuitBreakerConfig.custom()
                .slidingWindowSize(10)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(10))
                .minimumNumberOfCalls(5)
                .permittedNumberOfCallsInHalfOpenState(3)
                .build();

        // critical profile — DB (40% threshold, 30s wait)
        CircuitBreakerConfig criticalConfig = CircuitBreakerConfig.custom()
                .slidingWindowSize(10)
                .failureRateThreshold(40)
                .waitDurationInOpenState(Duration.ofSeconds(30))
                .minimumNumberOfCalls(3)
                .permittedNumberOfCallsInHalfOpenState(2)
                .build();

        CircuitBreakerRegistry registry = CircuitBreakerRegistry.ofDefaults();
        registry.circuitBreaker("gateway.redis", fastConfig);
        registry.circuitBreaker("gateway.db",    criticalConfig);
        return registry;
    }
}