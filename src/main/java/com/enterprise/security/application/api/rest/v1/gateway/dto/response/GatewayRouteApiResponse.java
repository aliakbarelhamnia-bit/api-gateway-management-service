package com.enterprise.security.application.api.rest.v1.gateway.dto.response;
import com.enterprise.security.application.domain.model.GatewayRoute;
import lombok.*; import java.time.Instant; import java.util.List; import java.util.Map;
@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class GatewayRouteApiResponse {
    private String id; private String name; private String routeType; private String status;
    private String path; private String host; private List<String> methods; private Integer priority;
    private String upstreamUrl; private List<String> upstreamUrls; private String upstreamPath;
    private String loadBalancingPolicy; private String stripPrefix;
    private Long rateLimitRpm; private Long rateLimitRps; private Long timeoutMs; private Integer retryAttempts;
    private Boolean authRequired; private List<String> requiredRoles; private List<String> requiredScopes;
    private Boolean corsEnabled; private Boolean tlsRequired; private Boolean active;
    private Map<String,String> addRequestHeaders; private List<String> policyIds;
    private Long requestsTotal; private Double errorRatePercent; private Long avgLatencyMs;
    private Instant lastRequestAt; private Integer version;
    private String tenantId; private Instant createdAt; private Instant updatedAt;

    public static GatewayRouteApiResponse from(GatewayRoute r) {
        return GatewayRouteApiResponse.builder()
            .id(r.getId()).name(r.getName())
            .routeType(r.getType()!=null?r.getType().name():"PROXY")
            .status(r.getStatus()!=null?r.getStatus().name():"DRAFT")
            .path(r.getPath()).host(r.getHost()).methods(r.getMethods()).priority(r.getPriority())
            .upstreamUrl(r.getUpstreamUrl()).upstreamUrls(r.getUpstreamUrls())
            .upstreamPath(r.getUpstreamPath()).stripPrefix(r.getStripPrefix())
            .loadBalancingPolicy(r.getLoadBalancingPolicy())
            .rateLimitRpm(r.getRateLimitRpm()).rateLimitRps(r.getRateLimitRps())
            .timeoutMs(r.getTimeoutMs()).retryAttempts(r.getRetryAttempts())
            .authRequired(r.getAuthRequired()).requiredRoles(r.getRequiredRoles())
            .requiredScopes(r.getRequiredScopes()).corsEnabled(r.getCorsEnabled())
            .tlsRequired(r.getTlsRequired()).active(r.getActive())
            .addRequestHeaders(r.getAddRequestHeaders()).policyIds(r.getPolicyIds())
            .requestsTotal(r.getRequestsTotal()).errorRatePercent(r.getErrorRatePercent())
            .avgLatencyMs(r.getAvgLatencyMs()).lastRequestAt(r.getLastRequestAt())
            .version(r.getVersion()).tenantId(r.getTenantId())
            .createdAt(r.getCreatedAt()).updatedAt(r.getUpdatedAt()).build();
    }
}
