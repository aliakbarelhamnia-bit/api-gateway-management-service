-- ═══════════════════════════════════════════════════════════════════════════
-- V3 — Console Gateway Routes (data-plane wiring for «Obsidian Ops»)
--
-- The admin console (tenant = `default`) sends EVERY request to the
-- gateway-runtime data-plane (:8080) under the prefix  /api/<svcKey>/… .
-- The data-plane polls THIS service for ACTIVE routes and reproduces the
-- old per-service reverse-proxy exactly:
--
--     path         /api/<key>/**         (Ant predicate)
--     stripPrefix  /api/<key>            (drops the 2 leading segments)
--     upstream     http://localhost:<port>
--
-- so the browser/app never talks to a service port directly and the console
-- React code needs ZERO change. auth_required = FALSE → the data-plane simply
-- forwards the Authorization header and each downstream service enforces its
-- own JWT (flip TRUE later for edge JWT once a JWKS is wired).
--
-- Fully idempotent (ON CONFLICT DO NOTHING / DO UPDATE) — safe to re-run.
-- V1, V2 and V900 are the only earlier migrations in this service, so V3 is
-- the next free Flyway slot.
-- ═══════════════════════════════════════════════════════════════════════════

-- ── 0) Ensure the tenants table exists ───────────────────────────────────
-- V900 creates this table but is numbered higher, so on a FRESH database it runs
-- AFTER this migration; create it here (idempotent, identical schema to V900) so
-- V3..V11 can register their tenant before V900 runs.
CREATE TABLE IF NOT EXISTS tenants (
    tenant_id          VARCHAR(100)  PRIMARY KEY,
    name               VARCHAR(200)  NOT NULL,
    plan               VARCHAR(50)   NOT NULL DEFAULT 'STANDARD',
    encryption_key_id  VARCHAR(200),
    isolation_level    VARCHAR(50)   NOT NULL DEFAULT 'ROW',
    is_active          BOOLEAN       NOT NULL DEFAULT TRUE
);

-- ── 1) Register the console tenant `default` ─────────────────────────────────
-- The kernel TenantResolutionFilter rejects any request whose tenant cannot be
-- resolved from this service's own `tenants` table. V900 only seeded
-- `tenant-001`; the console uses `default`, so register it here.
-- RLS: gateway_routes has ROW LEVEL SECURITY USING (tenant_id = current_setting('app.current_tenant')).
-- Set the tenant for THIS Flyway migration transaction so the seed INSERTs satisfy the policy
-- (at runtime the service sets app.current_tenant per request from the X-Tenant-Id header).
SET LOCAL app.current_tenant = 'default';

INSERT INTO tenants (tenant_id, name, plan, encryption_key_id, isolation_level, is_active)
VALUES ('default', 'Console Default Tenant', 'STANDARD', 'key-default', 'ROW', TRUE)
ON CONFLICT (tenant_id) DO UPDATE SET is_active = TRUE;

-- ── 2) One ACTIVE pass-through route per console service key ─────────────────
-- helper shape: each row maps  /api/<key>/**  →  http://localhost:<port>
INSERT INTO gateway_routes
    (id, tenant_id, name, description, type, status, path, strip_prefix,
     upstream_url, methods, priority, timeout_ms, auth_required, active, version,
     policy_ids, created_by, created_at, updated_at, published_at)
VALUES
    -- ── FREE tier (core security) ───────────────────────────────────────────
    ('gw-route-auth-default',        'default','console-auth',        'Console → auth-service',                'PROXY','ACTIVE','/api/auth/**',        '/api/auth',        'http://localhost:8081','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v206',NOW(),NOW(),NOW()),
    ('gw-route-identity-default',    'default','console-identity',    'Console → identity-service',            'PROXY','ACTIVE','/api/identity/**',    '/api/identity',    'http://localhost:8082','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v206',NOW(),NOW(),NOW()),
    ('gw-route-authz-default',       'default','console-authz',       'Console → authorization-service',       'PROXY','ACTIVE','/api/authz/**',       '/api/authz',       'http://localhost:8084','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v206',NOW(),NOW(),NOW()),
    ('gw-route-session-default',     'default','console-session',     'Console → session-service',             'PROXY','ACTIVE','/api/session/**',     '/api/session',     'http://localhost:8090','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v206',NOW(),NOW(),NOW()),
    ('gw-route-audit-default',       'default','console-audit',       'Console → audit-service',               'PROXY','ACTIVE','/api/audit/**',       '/api/audit',       'http://localhost:8087','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v206',NOW(),NOW(),NOW()),
    ('gw-route-config-default',      'default','console-config',      'Console → configuration-service',       'PROXY','ACTIVE','/api/config/**',      '/api/config',      'http://localhost:8093','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v206',NOW(),NOW(),NOW()),
    ('gw-route-gateway-default',     'default','console-gateway',     'Console → api-gateway-management (CP)', 'PROXY','ACTIVE','/api/gateway/**',     '/api/gateway',     'http://localhost:8125','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v206',NOW(),NOW(),NOW()),
    -- ── BRONZE tier (adaptive security) ─────────────────────────────────────
    ('gw-route-mfa-default',         'default','console-mfa',         'Console → mfa-service',                 'PROXY','ACTIVE','/api/mfa/**',         '/api/mfa',         'http://localhost:8088','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v206',NOW(),NOW(),NOW()),
    ('gw-route-risk-default',        'default','console-risk',        'Console → risk-intelligence-service',   'PROXY','ACTIVE','/api/risk/**',        '/api/risk',        'http://localhost:8100','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v206',NOW(),NOW(),NOW()),
    ('gw-route-fraud-default',       'default','console-fraud',       'Console → fraud-detection-service',     'PROXY','ACTIVE','/api/fraud/**',       '/api/fraud',       'http://localhost:8101','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v206',NOW(),NOW(),NOW()),
    ('gw-route-device-default',      'default','console-device',      'Console → device-fingerprint-service',  'PROXY','ACTIVE','/api/device/**',      '/api/device',      'http://localhost:8103','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v206',NOW(),NOW(),NOW()),
    ('gw-route-behavior-default',    'default','console-behavior',    'Console → behavioral-analytics-service','PROXY','ACTIVE','/api/behavior/**',    '/api/behavior',    'http://localhost:8105','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v206',NOW(),NOW(),NOW()),
    ('gw-route-notification-default','default','console-notification', 'Console → notification-service',       'PROXY','ACTIVE','/api/notification/**','/api/notification','http://localhost:8086','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v206',NOW(),NOW(),NOW()),
    ('gw-route-decision-default',    'default','console-decision',    'Console → decision-service',            'PROXY','ACTIVE','/api/decision/**',    '/api/decision',    'http://localhost:8095','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v206',NOW(),NOW(),NOW()),
    -- ── BUSINESS tier · Identity & Access (v206 — graduated working pages) ───
    ('gw-route-directory-default',   'default','console-directory',   'Console → directory-service',           'PROXY','ACTIVE','/api/directory/**',   '/api/directory',   'http://localhost:8153','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v206',NOW(),NOW(),NOW()),
    ('gw-route-federation-default',  'default','console-federation',  'Console → federation-service',          'PROXY','ACTIVE','/api/federation/**',  '/api/federation',  'http://localhost:8124','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v206',NOW(),NOW(),NOW()),
    ('gw-route-oauth2-default',      'default','console-oauth2',      'Console → oauth2-authorization-server', 'PROXY','ACTIVE','/api/oauth2/**',      '/api/oauth2',      'http://localhost:8120','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v206',NOW(),NOW(),NOW()),
    ('gw-route-oidc-default',        'default','console-oidc',        'Console → oidc-service',                'PROXY','ACTIVE','/api/oidc/**',        '/api/oidc',        'http://localhost:8121','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v206',NOW(),NOW(),NOW()),
    ('gw-route-saml-default',        'default','console-saml',        'Console → saml-idp-service',            'PROXY','ACTIVE','/api/saml/**',        '/api/saml',        'http://localhost:8122','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v206',NOW(),NOW(),NOW()),
    ('gw-route-scim-default',        'default','console-scim',        'Console → scim-provisioning-service',   'PROXY','ACTIVE','/api/scim/**',        '/api/scim',        'http://localhost:8123','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v206',NOW(),NOW(),NOW()),
    ('gw-route-passwordless-default','default','console-passwordless', 'Console → passwordless-identity-service','PROXY','ACTIVE','/api/passwordless/**','/api/passwordless','http://localhost:8162','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v206',NOW(),NOW(),NOW())
ON CONFLICT (id) DO NOTHING;
