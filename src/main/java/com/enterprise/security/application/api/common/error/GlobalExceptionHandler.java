package com.enterprise.security.application.api.common.error;
import com.enterprise.security.application.api.common.envelope.ApiResponse;
import com.enterprise.security.application.domain.exception.*;
import jakarta.servlet.http.HttpServletRequest; import lombok.extern.slf4j.Slf4j;
import org.springframework.http.*; import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
@Slf4j @RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(GatewayRouteNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> routeNotFound(GatewayRouteNotFoundException ex) {
        return ResponseEntity.status(404).body(ApiResponse.error("GW_404",ex.getMessage(),null,null)); }
    @ExceptionHandler(GatewayPolicyNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> policyNotFound(GatewayPolicyNotFoundException ex) {
        return ResponseEntity.status(404).body(ApiResponse.error("GW_404",ex.getMessage(),null,null)); }
    @ExceptionHandler(GatewayRouteConflictException.class)
    public ResponseEntity<ApiResponse<Void>> conflict(GatewayRouteConflictException ex) {
        return ResponseEntity.status(409).body(ApiResponse.error("GW_409",ex.getMessage(),null,null)); }
    @ExceptionHandler(GatewayValidationException.class)
    public ResponseEntity<ApiResponse<Void>> validation(GatewayValidationException ex) {
        return ResponseEntity.status(400).body(ApiResponse.error("GW_400",ex.getMessage(),null,null)); }
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiResponse<Void>> badArg(IllegalArgumentException ex) {
        return ResponseEntity.status(400).body(ApiResponse.error("GW_400",ex.getMessage(),null,null)); }
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> general(Exception ex, HttpServletRequest req) {
        log.error("GW error path={}: {}",req.getRequestURI(),ex.getMessage(),ex);
        return ResponseEntity.status(500).body(ApiResponse.error("GW_500","Internal server error",null,null)); }
}
