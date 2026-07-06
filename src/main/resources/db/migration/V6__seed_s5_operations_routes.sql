-- ═══════════════════════════════════════════════════════════════════════════
-- V6 — Console Gateway Routes · Operations (S5)  for «Obsidian Ops»
--
-- v209 graduates the final three BUSINESS «Operations» leaves into real working
-- console pages, completing the Operations group (S4 + S5). Each needs the SAME
-- data-plane pass-through that V3/V4/V5 created: the console (tenant = `default`)
-- calls gateway-runtime (:8080) under /api/<svcKey>/… and the data-plane strips
-- the 2-segment prefix and forwards to the service port:
--
--     path         /api/<key>/**            (Ant predicate)
--     stripPrefix  /api/<key>               (drops /api/<key>)
--     upstream     http://localhost:<port>
--
-- Keys → ports:  vulnmgmt→8135 · asm→8136 · watchlist→8111
--
-- The invariant that matters is api-serviceKey == gateway-route-key so the
-- StripPrefix lines up; the nav/route/resource slug may differ
-- (vuln-mgmt / attack-surface / watchlist).
--
-- A SEPARATE migration (not an edit of V3/V4/V5) so Flyway checksum validation
-- on any DB that already applied them is never broken. V1, V2, V3, V4, V5 and
-- V900 are the only earlier migrations, so V6 is the next free Flyway slot.
-- Fully idempotent (ON CONFLICT DO NOTHING / DO UPDATE) — safe to re-run.
-- ═══════════════════════════════════════════════════════════════════════════

-- ── 1) Console tenant `default` (no-op if a prior migration created it) ──────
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
    -- ── BUSINESS tier · Operations · S5 (v209 — graduated working pages) ─────
    ('gw-route-vulnmgmt-default',  'default','console-vulnmgmt',  'Console → vulnerability-management-service', 'PROXY','ACTIVE','/api/vulnmgmt/**',  '/api/vulnmgmt',  'http://localhost:8135','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v209',NOW(),NOW(),NOW()),
    ('gw-route-asm-default',       'default','console-asm',       'Console → attack-surface-management-service','PROXY','ACTIVE','/api/asm/**',       '/api/asm',       'http://localhost:8136','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v209',NOW(),NOW(),NOW()),
    ('gw-route-watchlist-default', 'default','console-watchlist', 'Console → watchlist-service',                'PROXY','ACTIVE','/api/watchlist/**', '/api/watchlist', 'http://localhost:8111','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v209',NOW(),NOW(),NOW())
ON CONFLICT (id) DO NOTHING;
