package com.enterprise.security.application.api.rest.v1.gateway.dto.response;

import lombok.Builder;
import lombok.Getter;
import java.util.List;

/** Keyset (seek) page of policies ordered by priority: rows + opaque nextCursor (null on last page). No totals. */
@Getter @Builder
public class GatewayPolicyCursorResponse {
    private final List<GatewayPolicyApiResponse> policies;
    private final String nextCursor;
    private final int pageSize;
}
