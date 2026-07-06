package com.enterprise.security.application.api.rest.v1.gateway.dto.request;
import jakarta.validation.constraints.*; import lombok.*; import java.util.List; import java.util.Map;
@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class CreateRouteRequest {
    @NotBlank String name; @NotBlank String path; String upstreamUrl;
    String description; String routeType; String host;
    List<String> methods; Map<String,String> matchHeaders; Map<String,String> matchQueryParams;
    Integer priority;
    String upstreamPath; String stripPrefix; List<String> upstreamUrls; String loadBalancingPolicy;
    Long rateLimitRpm; Long rateLimitRps; Long timeoutMs; Integer retryAttempts; Long retryDelayMs;
    Integer cbFailureRateThreshold; Integer cbWaitDurationSeconds;
    Boolean authRequired; List<String> requiredRoles; List<String> requiredScopes;
    Boolean corsEnabled; Boolean tlsRequired; Boolean csrfProtection;
    Map<String,String> addRequestHeaders; Map<String,String> addResponseHeaders; List<String> removeRequestHeaders;
    Boolean active; List<String> policyIds; String requestedBy;
}
