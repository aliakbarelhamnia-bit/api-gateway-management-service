package com.enterprise.security.application.api.rest.v1.gateway.dto.response;
import lombok.*;
@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class GatewayStatsResponse {
    private long totalRoutes; private long activeRoutes; private long draftRoutes; private long suspendedRoutes;
    private long totalPolicies; private long activePolicies; private long rateLimitPolicies; private long authPolicies;
    private long requestsLastHour; private long requestsLastDay;
    private double errorRatePercent; private double avgLatencyMs;
    private long openCircuitBreakers; private long rateLimitedRequests;
}
