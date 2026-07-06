package com.enterprise.security.application.api.rest.v1.gateway.dto.request;
import lombok.*; import java.util.List; import java.util.Map;
@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class PatchRouteRequest {
    String name; String path; String upstreamUrl; String upstreamPath; String stripPrefix;
    List<String> upstreamUrls; String loadBalancingPolicy; Integer priority;
    Long rateLimitRpm; Long rateLimitRps; Long timeoutMs; Integer retryAttempts;
    Boolean authRequired; Boolean corsEnabled; Boolean tlsRequired;
    List<String> methods; List<String> requiredRoles; List<String> requiredScopes;
    Map<String,String> addRequestHeaders; Map<String,String> addResponseHeaders;
    Boolean active; String requestedBy;
}
