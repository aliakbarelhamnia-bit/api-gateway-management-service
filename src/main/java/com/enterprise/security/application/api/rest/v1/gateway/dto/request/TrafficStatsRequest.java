package com.enterprise.security.application.api.rest.v1.gateway.dto.request;
import lombok.*; import java.time.Instant; import java.util.List;
@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class TrafficStatsRequest { String routeId; String window; Instant from; Instant to; List<String> metrics; }
