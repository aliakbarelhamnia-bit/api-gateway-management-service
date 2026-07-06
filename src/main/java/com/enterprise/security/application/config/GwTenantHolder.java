package com.enterprise.security.application.config;

/**
 * Holds the current request's tenant id on the thread so {@link TenantAwareDataSource} can
 * mirror it into the PostgreSQL session variable {@code app.current_tenant}. The Row-Level
 * Security policies on gateway_routes / gateway_policies / gateway_traffic_stats read that
 * variable via {@code current_setting('app.current_tenant', true)}; without it set, the policy
 * sees NULL and filters out every row (and rejects inserts).
 */
public final class GwTenantHolder {

    private static final ThreadLocal<String> TENANT = new ThreadLocal<>();

    private GwTenantHolder() {
    }

    public static void set(String tenantId) {
        TENANT.set(tenantId);
    }

    public static String get() {
        return TENANT.get();
    }

    public static void clear() {
        TENANT.remove();
    }
}
