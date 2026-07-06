package com.enterprise.security.application.domain.exception;
public class GatewayValidationException extends RuntimeException {
    public GatewayValidationException(String msg) { super(msg); }
    public GatewayValidationException(String msg, Throwable cause) { super(msg, cause); }
}
