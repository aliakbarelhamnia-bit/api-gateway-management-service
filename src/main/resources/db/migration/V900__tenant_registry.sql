-- ═══════════════════════════════════════════════════════════════════════
-- V900 — Tenant Registry (kernel requirement)
-- The kernel's TenantResolutionFilter rejects every request whose tenant
-- cannot be resolved from a `tenants` table in THIS service's own database.
-- Each service therefore needs this table; this migration guarantees it
-- exists and that the default tenant (tenant-001) is present and active.
-- Fully idempotent — safe to run on fresh or already-seeded databases.
-- ═══════════════════════════════════════════════════════════════════════

CREATE TABLE IF NOT EXISTS tenants (
    tenant_id          VARCHAR(100)  PRIMARY KEY,
    name               VARCHAR(200)  NOT NULL,
    plan               VARCHAR(50)   NOT NULL DEFAULT 'STANDARD',  -- FREE | STANDARD | ENTERPRISE
    encryption_key_id  VARCHAR(200),
    isolation_level    VARCHAR(50)   NOT NULL DEFAULT 'ROW',       -- ROW | SCHEMA | DATABASE
    is_active          BOOLEAN       NOT NULL DEFAULT TRUE
);

INSERT INTO tenants (tenant_id, name, plan, encryption_key_id, isolation_level, is_active)
VALUES ('tenant-001', 'Demo Tenant', 'STANDARD', 'key-tenant-001', 'ROW', TRUE)
ON CONFLICT (tenant_id) DO UPDATE SET is_active = TRUE;
