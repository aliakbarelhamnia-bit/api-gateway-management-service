package com.enterprise.security.application.api.rest.v1.gateway.dto.request;
import lombok.*; import java.time.Instant;
@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class IngestTrafficRequest {
    String routeId; String routeName; long requestCount; long successCount; long clientErrors; long serverErrors;
    long rateLimitedCount; long blockedCount; long upstreamTimeouts;
    double latencyP50Ms; double latencyP95Ms; double latencyP99Ms; double latencyAvgMs;
    long bytesIn; long bytesOut; Instant bucketStart; Instant bucketEnd; String windowSize;
}
