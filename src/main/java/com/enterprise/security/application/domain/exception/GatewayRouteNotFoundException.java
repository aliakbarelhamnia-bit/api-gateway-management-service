package com.enterprise.security.application.domain.exception;

public class GatewayRouteNotFoundException extends RuntimeException {
    public GatewayRouteNotFoundException(String id) {
        super("Gateway route not found: " + id);
    }
}
