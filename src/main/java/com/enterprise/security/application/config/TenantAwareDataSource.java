package com.enterprise.security.application.config;

import com.enterprise.security.kernel.rls.TenantRls;

import org.springframework.jdbc.datasource.DelegatingDataSource;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;

/**
 * Wraps the application DataSource so every borrowed JDBC connection has the PostgreSQL session
 * variable {@code app.current_tenant} set to the current request tenant (from
 * {@link GwTenantHolder}). The gateway_* tables enforce Row-Level Security with
 * {@code USING (tenant_id = current_setting('app.current_tenant', true))}; without this the
 * policy sees NULL and filters out every row (and blocks inserts), which is what left the
 * data-plane with an empty route table and the console login returning 404.
 *
 * <p>The value is re-applied on every borrow at <em>session</em> scope (so it survives the
 * non-transactional single-statement queries JdbcTemplate issues). Because every borrow
 * overwrites it, a pooled connection never leaks a previous tenant. When there is no request
 * tenant (startup / background threads) it is set to '' and RLS yields nothing; Flyway seed
 * migrations set their own tenant via {@code SET LOCAL} for their own transaction.
 */
public class TenantAwareDataSource extends DelegatingDataSource {

    public TenantAwareDataSource(DataSource targetDataSource) {
        super(targetDataSource);
    }

    @Override
    public Connection getConnection() throws SQLException {
        return applyTenant(super.getConnection());
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        return applyTenant(super.getConnection(username, password));
    }

    private Connection applyTenant(Connection connection) throws SQLException {
        String tenantId = GwTenantHolder.get();
        try {
            TenantRls.bindSession(connection, tenantId);
        } catch (SQLException ex) {
            connection.close();
            throw ex;
        }
        return connection;
    }
}
