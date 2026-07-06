package com.enterprise.security.application.domain.exception;
public class GatewayPolicyNotFoundException extends RuntimeException {
    public GatewayPolicyNotFoundException(String id) { super("Gateway policy not found: " + id); }
}
