-- ═══════════════════════════════════════════════════════════════════════════
-- V10 — Console Gateway Routes · Integration (S9)  for «Obsidian Ops»
--
-- v213 graduates the LAST three BUSINESS «Integration» leaves into real working
-- console pages, completing that group. Each needs the SAME data-plane
-- pass-through that V3..V9 created: the console (tenant = `default`) calls
-- gateway-runtime (:8080) under /api/<svcKey>/… and the data-plane strips the
-- 2-segment prefix and forwards to the service port:
--
--     path         /api/<key>/**            (Ant predicate)
--     stripPrefix  /api/<key>               (drops /api/<key>)
--     upstream     http://localhost:<port>
--
-- Keys → ports:  csi→8158 · siem→8117 · saas→8159
--
-- NOTE on naming: the api/route key must be a valid JS identifier (used as
-- api.<key> in the console) AND must equal the gateway route key so StripPrefix
-- lines up. The three services are mounted at /api/v1/csi, /api/v1/siem and
-- /api/v1/saas respectively, so keys csi/siem/saas map cleanly (strip /api/csi
-- → forward /api/v1/csi/…). The nav/route/resource slug may differ for
-- readability (cloud-security / siem / saas-security). All three keys and slugs
-- were collision-checked against existing api keys, route keys and route slugs
-- = 0 collisions.
--
-- A SEPARATE migration (not an edit of V3..V9) so Flyway checksum validation on
-- any DB that already applied them is never broken. V1..V9 and V900 are the only
-- earlier migrations, so V10 is the next free Flyway slot. Because gateway_db may
-- already have V900 applied, spring.flyway.out-of-order=true is set on this
-- service so these lower-numbered seeds apply cleanly. Fully idempotent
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
    -- ── BUSINESS tier · Integration · S9 (v213 — graduated working pages) ────
    ('gw-route-csi-default',  'default','console-csi',  'Console → cloud-security-integration-service', 'PROXY','ACTIVE','/api/csi/**',  '/api/csi',  'http://localhost:8158','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v213',NOW(),NOW(),NOW()),
    ('gw-route-siem-default', 'default','console-siem', 'Console → siem-integration-service',           'PROXY','ACTIVE','/api/siem/**', '/api/siem', 'http://localhost:8117','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v213',NOW(),NOW(),NOW()),
    ('gw-route-saas-default', 'default','console-saas', 'Console → saas-security-integration-service',  'PROXY','ACTIVE','/api/saas/**', '/api/saas', 'http://localhost:8159','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v213',NOW(),NOW(),NOW())
ON CONFLICT (id) DO NOTHING;
