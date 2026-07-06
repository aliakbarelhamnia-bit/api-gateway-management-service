package com.enterprise.security.application.api.rest.v1.gateway.dto.response;
import com.enterprise.security.application.domain.model.GatewayPolicy;
import lombok.*; import java.time.Instant; import java.util.List; import java.util.Map;
@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class GatewayPolicyApiResponse {
    private String id; private String name; private String policyType; private String scope;
    private Integer priority; private List<String> routeIds; private List<String> pathPatterns;
    private Long rateLimit; private String rateLimitUnit; private String rateLimitKey; private Long burstCapacity;
    private Integer failureRateThreshold; private Integer waitDurationInOpenState;
    private List<String> requiredRoles; private List<String> requiredScopes;
    private List<String> ipAllowlist; private List<String> ipBlocklist;
    private List<String> corsAllowedOrigins; private Boolean corsAllowCredentials;
    private Long cacheTtlSeconds; private Map<String,Object> config;
    private Boolean active; private Integer version; private String tenantId;
    private Instant createdAt; private Instant updatedAt;

    public static GatewayPolicyApiResponse from(GatewayPolicy p) {
        return GatewayPolicyApiResponse.builder()
            .id(p.getId()).name(p.getName())
            .policyType(p.getType()!=null?p.getType().name():null)
            .scope(p.getScope()!=null?p.getScope().name():null)
            .priority(p.getPriority()).routeIds(p.getRouteIds()).pathPatterns(p.getPathPatterns())
            .rateLimit(p.getRateLimit()).rateLimitUnit(p.getRateLimitUnit())
            .rateLimitKey(p.getRateLimitKey()).burstCapacity(p.getBurstCapacity())
            .failureRateThreshold(p.getFailureRateThreshold())
            .waitDurationInOpenState(p.getWaitDurationInOpenState())
            .requiredRoles(p.getRequiredRoles()).requiredScopes(p.getRequiredScopes())
            .ipAllowlist("ALLOWLIST".equals(p.getIpListType())?p.getIpList():null)
            .ipBlocklist("BLOCKLIST".equals(p.getIpListType())?p.getIpList():null)
            .corsAllowedOrigins(p.getCorsAllowedOrigins()).corsAllowCredentials(p.getCorsAllowCredentials())
            .cacheTtlSeconds(p.getCacheTtlSeconds()).config(p.getConfig())
            .active(p.getActive()).version(p.getVersion()).tenantId(p.getTenantId())
            .createdAt(p.getCreatedAt()).updatedAt(p.getUpdatedAt()).build();
    }
}
