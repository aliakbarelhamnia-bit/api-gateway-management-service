-- ═══════════════════════════════════════════════════════════════════════════
-- V9 — Console Gateway Routes · Integration (S8)  for «Obsidian Ops»
--
-- v212 graduates three of the BUSINESS «Integration» leaves into real working
-- console pages. Each needs the SAME data-plane pass-through that V3..V8
-- created: the console (tenant = `default`) calls gateway-runtime (:8080) under
-- /api/<svcKey>/… and the data-plane strips the 2-segment prefix and forwards to
-- the service port:
--
--     path         /api/<key>/**            (Ant predicate)
--     stripPrefix  /api/<key>               (drops /api/<key>)
--     upstream     http://localhost:<port>
--
-- Keys → ports:  assets→8137 · backup→8143 · retention→8142
--
-- NOTE on naming: the api/route key must be a valid JS identifier (used as
-- api.<key> in the console), so asset-inventory-service uses key `assets` while
-- the service itself is mounted at /api/v1/asset-inventory — the gateway strips
-- /api/assets and forwards the rest (/api/v1/asset-inventory/…) unchanged. The
-- invariant that matters is api-serviceKey == gateway-route-key
-- (assets/backup/retention) so the StripPrefix lines up; the nav/route/resource
-- slug may differ (asset-inventory / backup / retention). All three keys and
-- slugs were collision-checked against existing api keys, route keys and route
-- slugs = 0 collisions.
--
-- A SEPARATE migration (not an edit of V3..V8) so Flyway checksum validation on
-- any DB that already applied them is never broken. V1..V8 and V900 are the only
-- earlier migrations, so V9 is the next free Flyway slot. Fully idempotent
-- (ON CONFLICT DO NOTHING / DO UPDATE).
-- ═══════════════════════════════════════════════════════════════════════════

-- ── 1) Console tenant `default` (no-op if a prior migration created it) ──────
-- RLS: gateway_routes has ROW LEVEL SECURITY USING (tenant_id = current_setting('app.current_tenant')).
-- Set the tenant for THIS Flyway migration transaction so the seed INSERTs satisfy the policy
-- (at runtime the service sets app.current_tenant per request from the X-Tenant-Id header).
SET LOCAL app.current_tenant = 'default';

INSERT INTO tenants (tenant_id, name, plan, encryption_key_id, isolation_level, is_active)
VALUES ('default', 'Console Default Tenant', 'STANDARD', 'key-default', 'ROW', TRUE)
ON CONFLICT (tenant_id) DO UPDATE SET is_active = TRUE;

-- ── 2) One ACTIVE pass-through route per Integration service key ─────────────
INSERT INTO gateway_routes
    (id, tenant_id, name, description, type, status, path, strip_prefix,
     upstream_url, methods, priority, timeout_ms, auth_required, active, version,
     policy_ids, created_by, created_at, updated_at, published_at)
VALUES
    -- ── BUSINESS tier · Integration · S8 (v212 — graduated working pages) ────
    ('gw-route-assets-default',    'default','console-assets',    'Console → asset-inventory-service', 'PROXY','ACTIVE','/api/assets/**',    '/api/assets',    'http://localhost:8137','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v212',NOW(),NOW(),NOW()),
    ('gw-route-backup-default',    'default','console-backup',    'Console → backup-recovery-service', 'PROXY','ACTIVE','/api/backup/**',    '/api/backup',    'http://localhost:8143','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v212',NOW(),NOW(),NOW()),
    ('gw-route-retention-default', 'default','console-retention', 'Console → data-retention-service',  'PROXY','ACTIVE','/api/retention/**', '/api/retention', 'http://localhost:8142','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v212',NOW(),NOW(),NOW())
ON CONFLICT (id) DO NOTHING;
