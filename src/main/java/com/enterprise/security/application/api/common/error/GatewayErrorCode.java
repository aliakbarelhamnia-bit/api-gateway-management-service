package com.enterprise.security.application.api.common.error;
import lombok.*;
@Getter @RequiredArgsConstructor
public enum GatewayErrorCode {
    GW_ROUTE_NOT_FOUND("GW_404","Route not found"),
    GW_POLICY_NOT_FOUND("GW_404","Policy not found"),
    GW_ROUTE_CONFLICT("GW_409","Route name/path conflict"),
    GW_VALIDATION("GW_400","Validation failed"),
    GW_RATE_LIMITED("GW_429","Too many requests"),
    GW_INTERNAL("GW_500","Internal error");
    private final String code; private final String defaultMessage;
}
