package com.enterprise.security.application.infrastructure.health;

import com.enterprise.security.application.domain.port.GatewayRouteRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component("gatewayService")
@RequiredArgsConstructor
public class GatewayServiceHealthIndicator implements HealthIndicator {

    private final GatewayRouteRepository routeRepo;
    private final RedisTemplate<String, Object> redis;

    @Override
    public Health health() {
        try {
            long totalRoutes = routeRepo.countTotal("health-check");
            String redisStatus = redis.getConnectionFactory() != null ? "UP" : "DOWN";
            return Health.up()
                    .withDetail("db", "UP")
                    .withDetail("totalRoutes", totalRoutes)
                    .withDetail("redis", redisStatus)
                    .build();
        } catch (Exception e) {
            log.warn("GatewayService health check failed: {}", e.getMessage());
            return Health.down().withDetail("error", e.getMessage()).build();
        }
    }
}
