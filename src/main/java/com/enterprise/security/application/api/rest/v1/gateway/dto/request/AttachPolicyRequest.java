package com.enterprise.security.application.api.rest.v1.gateway.dto.request;
import lombok.*; import java.util.List;
@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class AttachPolicyRequest { List<String> routeIds; List<String> pathPatterns; String requestedBy; }
