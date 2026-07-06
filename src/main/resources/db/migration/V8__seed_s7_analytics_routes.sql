-- ═══════════════════════════════════════════════════════════════════════════
-- V8 — Console Gateway Routes · Analytics (S7)  for «Obsidian Ops»
--
-- v211 graduates the two BUSINESS «Analytics» leaves into real working console
-- pages. Each needs the SAME data-plane pass-through that V3..V7 created: the
-- console (tenant = `default`) calls gateway-runtime (:8080) under
-- /api/<svcKey>/… and the data-plane strips the 2-segment prefix and forwards to
-- the service port:
--
--     path         /api/<key>/**            (Ant predicate)
--     stripPrefix  /api/<key>               (drops /api/<key>)
--     upstream     http://localhost:<port>
--
-- Keys → ports:  reporting→8110 · analytics→8115
--
-- NOTE: reporting-analytics-service (8110) has NO class-level base path — its
-- controller serves /api/v1/reports/*, /api/v1/metrics/*, /api/v1/dashboards/*
-- AND /api/v1/analytics/* directly. analytics-service (8115) owns the
-- /api/v1/analytics base too. There is no clash because each console page is
-- routed through its OWN gateway key (reporting→8110, analytics→8115): the
-- data-plane strips /api/<key> and forwards to the right upstream, so the
-- overlapping /api/v1/analytics internal path lands on the correct service.
-- The invariant that matters is api-serviceKey == gateway-route-key
-- (reporting/analytics) so the StripPrefix lines up; nav/route/resource slug
-- matches here (reporting / analytics).
--
-- A SEPARATE migration (not an edit of V3..V7) so Flyway checksum validation on
-- any DB that already applied them is never broken. V1, V2, V3, V4, V5, V6, V7
-- and V900 are the only earlier migrations, so V8 is the next free Flyway slot.
-- Fully idempotent (ON CONFLICT DO NOTHING / DO UPDATE).
-- ═══════════════════════════════════════════════════════════════════════════

-- ── 1) Console tenant `default` (no-op if a prior migration created it) ──────
-- RLS: gateway_routes has ROW LEVEL SECURITY USING (tenant_id = current_setting('app.current_tenant')).
-- Set the tenant for THIS Flyway migration transaction so the seed INSERTs satisfy the policy
-- (at runtime the service sets app.current_tenant per request from the X-Tenant-Id header).
SET LOCAL app.current_tenant = 'default';

INSERT INTO tenants (tenant_id, name, plan, encryption_key_id, isolation_level, is_active)
VALUES ('default', 'Console Default Tenant', 'STANDARD', 'key-default', 'ROW', TRUE)
ON CONFLICT (tenant_id) DO UPDATE SET is_active = TRUE;

-- ── 2) One ACTIVE pass-through route per Analytics service key ───────────────
INSERT INTO gateway_routes
    (id, tenant_id, name, description, type, status, path, strip_prefix,
     upstream_url, methods, priority, timeout_ms, auth_required, active, version,
     policy_ids, created_by, created_at, updated_at, published_at)
VALUES
    -- ── BUSINESS tier · Analytics · S7 (v211 — graduated working pages) ──────
    ('gw-route-reporting-default', 'default','console-reporting', 'Console → reporting-analytics-service', 'PROXY','ACTIVE','/api/reporting/**', '/api/reporting', 'http://localhost:8110','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v211',NOW(),NOW(),NOW()),
    ('gw-route-analytics-default', 'default','console-analytics', 'Console → analytics-service',           'PROXY','ACTIVE','/api/analytics/**', '/api/analytics', 'http://localhost:8115','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v211',NOW(),NOW(),NOW())
ON CONFLICT (id) DO NOTHING;
