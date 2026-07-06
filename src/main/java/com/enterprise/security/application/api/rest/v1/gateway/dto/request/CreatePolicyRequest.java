package com.enterprise.security.application.api.rest.v1.gateway.dto.request;
import jakarta.validation.constraints.*; import lombok.*; import java.util.List; import java.util.Map;
@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class CreatePolicyRequest {
    @NotBlank String name; @NotBlank String policyType; String scope; Integer priority;
    List<String> routeIds; List<String> pathPatterns;
    Long rateLimit; String rateLimitUnit; String rateLimitKey; Long burstCapacity;
    Integer failureRateThreshold; Integer waitDurationInOpenState; Integer permittedCallsInHalfOpen;
    String jwtIssuer; String jwtAudience; List<String> requiredRoles; List<String> requiredScopes;
    List<String> ipAllowlist; List<String> ipBlocklist;
    List<String> corsAllowedOrigins; List<String> corsAllowedMethods; Boolean corsAllowCredentials; Long corsMaxAge;
    Long cacheTtlSeconds; Boolean cacheByTenant;
    Map<String,Object> config; Boolean active; String requestedBy;
}
