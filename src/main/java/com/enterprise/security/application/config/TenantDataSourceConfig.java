package com.enterprise.security.application.config;

import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

/**
 * Decorates the auto-configured DataSource with {@link TenantAwareDataSource} so that both
 * Flyway (at startup) and every JdbcTemplate query (at runtime) carry the tenant into the
 * PostgreSQL session for the gateway_* Row-Level-Security policies. Registered as a
 * {@code static @Bean} BeanPostProcessor so it is in place before the DataSource is created,
 * and guarded against double-wrapping.
 */
@Configuration
public class TenantDataSourceConfig {

    @Bean
    static BeanPostProcessor tenantAwareDataSourcePostProcessor() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                if (bean instanceof DataSource dataSource && !(bean instanceof TenantAwareDataSource)) {
                    return new TenantAwareDataSource(dataSource);
                }
                return bean;
            }
        };
    }
}
