-- ═══════════════════════════════════════════════════════════════════════════
-- V7 — Console Gateway Routes · Governance (S6)  for «Obsidian Ops»
--
-- v210 graduates the three BUSINESS «Governance» leaves into real working
-- console pages. Each needs the SAME data-plane pass-through that V3..V6
-- created: the console (tenant = `default`) calls gateway-runtime (:8080) under
-- /api/<svcKey>/… and the data-plane strips the 2-segment prefix and forwards to
-- the service port:
--
--     path         /api/<key>/**            (Ant predicate)
--     stripPrefix  /api/<key>               (drops /api/<key>)
--     upstream     http://localhost:<port>
--
-- Keys → ports:  compliance→8146 · consent→8127 · workflow→8134
--
-- NOTE on naming: the FREE-tier console already owns the slug «/compliance»
-- (served by audit-service via the `audit` route key). This standalone
-- compliance-service therefore uses gateway route key `compliance` (free — only
-- `audit` was taken) while the console page mounts at slug «/compliance-mgmt».
-- The invariant that matters is api-serviceKey == gateway-route-key
-- (compliance/consent/workflow) so the StripPrefix lines up; the nav/route/
-- resource slug may differ (compliance-mgmt / consent / workflows).
--
-- A SEPARATE migration (not an edit of V3/V4/V5/V6) so Flyway checksum
-- validation on any DB that already applied them is never broken. V1, V2, V3,
-- V4, V5, V6 and V900 are the only earlier migrations, so V7 is the next free
-- Flyway slot. Fully idempotent (ON CONFLICT DO NOTHING / DO UPDATE).
-- ═══════════════════════════════════════════════════════════════════════════

-- ── 1) Console tenant `default` (no-op if a prior migration created it) ──────
-- RLS: gateway_routes has ROW LEVEL SECURITY USING (tenant_id = current_setting('app.current_tenant')).
-- Set the tenant for THIS Flyway migration transaction so the seed INSERTs satisfy the policy
-- (at runtime the service sets app.current_tenant per request from the X-Tenant-Id header).
SET LOCAL app.current_tenant = 'default';

INSERT INTO tenants (tenant_id, name, plan, encryption_key_id, isolation_level, is_active)
VALUES ('default', 'Console Default Tenant', 'STANDARD', 'key-default', 'ROW', TRUE)
ON CONFLICT (tenant_id) DO UPDATE SET is_active = TRUE;

-- ── 2) One ACTIVE pass-through route per Governance service key ──────────────
INSERT INTO gateway_routes
    (id, tenant_id, name, description, type, status, path, strip_prefix,
     upstream_url, methods, priority, timeout_ms, auth_required, active, version,
     policy_ids, created_by, created_at, updated_at, published_at)
VALUES
    -- ── BUSINESS tier · Governance · S6 (v210 — graduated working pages) ─────
    ('gw-route-compliance-default', 'default','console-compliance', 'Console → compliance-service',          'PROXY','ACTIVE','/api/compliance/**', '/api/compliance', 'http://localhost:8146','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v210',NOW(),NOW(),NOW()),
    ('gw-route-consent-default',    'default','console-consent',    'Console → consent-management-service',   'PROXY','ACTIVE','/api/consent/**',    '/api/consent',    'http://localhost:8127','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v210',NOW(),NOW(),NOW()),
    ('gw-route-workflow-default',   'default','console-workflow',   'Console → workflow-approval-service',    'PROXY','ACTIVE','/api/workflow/**',   '/api/workflow',   'http://localhost:8134','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v210',NOW(),NOW(),NOW())
ON CONFLICT (id) DO NOTHING;
