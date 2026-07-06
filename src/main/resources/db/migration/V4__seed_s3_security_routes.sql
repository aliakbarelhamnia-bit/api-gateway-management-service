-- ═══════════════════════════════════════════════════════════════════════════
-- V4 — Console Gateway Routes · Security (S3)  for «Obsidian Ops»
--
-- v207 graduates the BUSINESS «Security» group into 4 real working console
-- pages. Each needs the SAME data-plane pass-through that V3 created for the
-- Identity & Access pages: the console (tenant = `default`) calls
-- gateway-runtime (:8080) under  /api/<svcKey>/…  and the data-plane strips the
-- 2-segment prefix and forwards to the service port:
--
--     path         /api/<key>/**            (Ant predicate)
--     stripPrefix  /api/<key>               (drops /api/<key>)
--     upstream     http://localhost:<port>
--
-- Keys → ports:  anomaly→8141 · geo→8104 · policymgmt→8109 · threat→8102
--
-- A SEPARATE migration (not an edit of V3) so Flyway checksum validation on any
-- DB that already applied V3 is never broken. V1, V2, V3 and V900 are the only
-- earlier migrations in this service, so V4 is the next free Flyway slot.
-- Fully idempotent (ON CONFLICT DO NOTHING / DO UPDATE) — safe to re-run.
-- ═══════════════════════════════════════════════════════════════════════════

-- ── 1) Console tenant `default` (no-op if V3 already created it) ─────────────
-- RLS: gateway_routes has ROW LEVEL SECURITY USING (tenant_id = current_setting('app.current_tenant')).
-- Set the tenant for THIS Flyway migration transaction so the seed INSERTs satisfy the policy
-- (at runtime the service sets app.current_tenant per request from the X-Tenant-Id header).
SET LOCAL app.current_tenant = 'default';

INSERT INTO tenants (tenant_id, name, plan, encryption_key_id, isolation_level, is_active)
VALUES ('default', 'Console Default Tenant', 'STANDARD', 'key-default', 'ROW', TRUE)
ON CONFLICT (tenant_id) DO UPDATE SET is_active = TRUE;

-- ── 2) One ACTIVE pass-through route per Security service key ────────────────
INSERT INTO gateway_routes
    (id, tenant_id, name, description, type, status, path, strip_prefix,
     upstream_url, methods, priority, timeout_ms, auth_required, active, version,
     policy_ids, created_by, created_at, updated_at, published_at)
VALUES
    -- ── BUSINESS tier · Security · S3 (v207 — graduated working pages) ───────
    ('gw-route-anomaly-default',    'default','console-anomaly',    'Console → anomaly-detection-service',   'PROXY','ACTIVE','/api/anomaly/**',    '/api/anomaly',    'http://localhost:8141','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v207',NOW(),NOW(),NOW()),
    ('gw-route-geo-default',        'default','console-geo',        'Console → geo-intelligence-service',    'PROXY','ACTIVE','/api/geo/**',        '/api/geo',        'http://localhost:8104','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v207',NOW(),NOW(),NOW()),
    ('gw-route-policymgmt-default', 'default','console-policymgmt', 'Console → policy-management-service',    'PROXY','ACTIVE','/api/policymgmt/**', '/api/policymgmt', 'http://localhost:8109','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v207',NOW(),NOW(),NOW()),
    ('gw-route-threat-default',     'default','console-threat',     'Console → threat-intelligence-service', 'PROXY','ACTIVE','/api/threat/**',     '/api/threat',     'http://localhost:8102','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v207',NOW(),NOW(),NOW())
ON CONFLICT (id) DO NOTHING;
