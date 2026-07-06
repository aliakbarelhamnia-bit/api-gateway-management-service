package com.enterprise.security.application.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Reads the {@code X-Tenant-Id} header and publishes it via {@link GwTenantHolder} for the
 * duration of the request, so {@link TenantAwareDataSource} can set the RLS tenant on every
 * JDBC connection used while handling that request. Ordered first so the value is present
 * before any controller or repository runs. If the header is absent the holder is left unset,
 * so RLS simply yields no rows (fail-closed) for non-tenant requests such as actuator probes.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GwTenantFilter extends OncePerRequestFilter {

    private static final String TENANT_HEADER = "X-Tenant-Id";

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String tenantId = request.getHeader(TENANT_HEADER);
        boolean applied = false;
        if (tenantId != null && !tenantId.isBlank()) {
            GwTenantHolder.set(tenantId.trim());
            applied = true;
        }
        try {
            filterChain.doFilter(request, response);
        } finally {
            if (applied) {
                GwTenantHolder.clear();
            }
        }
    }
}
