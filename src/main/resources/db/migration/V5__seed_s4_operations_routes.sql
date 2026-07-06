-- ═══════════════════════════════════════════════════════════════════════════
-- V5 — Console Gateway Routes · Operations (S4)  for «Obsidian Ops»
--
-- v208 graduates the first three BUSINESS «Operations» leaves into real working
-- console pages. Each needs the SAME data-plane pass-through that V3/V4 created:
-- the console (tenant = `default`) calls gateway-runtime (:8080) under
-- /api/<svcKey>/…  and the data-plane strips the 2-segment prefix and forwards
-- to the service port:
--
--     path         /api/<key>/**            (Ant predicate)
--     stripPrefix  /api/<key>               (drops /api/<key>)
--     upstream     http://localhost:<port>
--
-- Keys → ports:  alertmgmt→8106 · incident→8107 · casemgmt→8112
--
-- NOTE: the FREE tier already owns route key `alerts` (audit-service) and
-- `fraud-cases`, so the alert-management page deliberately uses key `alertmgmt`
-- (not `alerts`) to avoid a collision. The invariant that matters is
-- api-serviceKey == gateway-route-key so StripPrefix lines up.
--
-- A SEPARATE migration (not an edit of V3/V4) so Flyway checksum validation on
-- any DB that already applied them is never broken. V1, V2, V3, V4 and V900 are
-- the only earlier migrations, so V5 is the next free Flyway slot.
-- Fully idempotent (ON CONFLICT DO NOTHING / DO UPDATE) — safe to re-run.
-- ═══════════════════════════════════════════════════════════════════════════

-- ── 1) Console tenant `default` (no-op if V3/V4 already created it) ──────────
-- RLS: gateway_routes has ROW LEVEL SECURITY USING (tenant_id = current_setting('app.current_tenant')).
-- Set the tenant for THIS Flyway migration transaction so the seed INSERTs satisfy the policy
-- (at runtime the service sets app.current_tenant per request from the X-Tenant-Id header).
SET LOCAL app.current_tenant = 'default';

INSERT INTO tenants (tenant_id, name, plan, encryption_key_id, isolation_level, is_active)
VALUES ('default', 'Console Default Tenant', 'STANDARD', 'key-default', 'ROW', TRUE)
ON CONFLICT (tenant_id) DO UPDATE SET is_active = TRUE;

-- ── 2) One ACTIVE pass-through route per Operations service key ──────────────
INSERT INTO gateway_routes
    (id, tenant_id, name, description, type, status, path, strip_prefix,
     upstream_url, methods, priority, timeout_ms, auth_required, active, version,
     policy_ids, created_by, created_at, updated_at, published_at)
VALUES
    -- ── BUSINESS tier · Operations · S4 (v208 — graduated working pages) ─────
    ('gw-route-alertmgmt-default', 'default','console-alertmgmt', 'Console → alert-management-service', 'PROXY','ACTIVE','/api/alertmgmt/**', '/api/alertmgmt', 'http://localhost:8106','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v208',NOW(),NOW(),NOW()),
    ('gw-route-incident-default',  'default','console-incident',  'Console → incident-service',         'PROXY','ACTIVE','/api/incident/**',  '/api/incident',  'http://localhost:8107','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v208',NOW(),NOW(),NOW()),
    ('gw-route-casemgmt-default',  'default','console-casemgmt',  'Console → case-management-service',  'PROXY','ACTIVE','/api/casemgmt/**',  '/api/casemgmt',  'http://localhost:8112','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v208',NOW(),NOW(),NOW())
ON CONFLICT (id) DO NOTHING;
