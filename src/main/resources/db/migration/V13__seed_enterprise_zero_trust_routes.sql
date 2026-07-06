-- ═══════════════════════════════════════════════════════════════════════════
-- V13 — Console Gateway Routes · ENTERPRISE «Zero Trust» (D2)  «Obsidian Ops»
--
-- v221 graduates the SECOND ENTERPRISE domain — ZERO TRUST — into real, working
-- console pages. Each leaf gets the SAME data-plane pass-through that V3..V12
-- created: the console (tenant = `default`) calls gateway-runtime (:8080) under
-- /api/<svcKey>/… and the data-plane strips the 2-segment prefix and forwards
-- to the service port:
--
--     path         /api/<key>/**            (Ant predicate)
--     stripPrefix  /api/<key>               (drops /api/<key>)
--     upstream     http://localhost:<port>
--
-- Keys → ports:  cverify→8156 · decengine→8085 · ztp→8155
--
-- MOUNTING (the console always sends the FULL service-local path, so prefixes
-- line up after the 2-segment strip):
--  · continuous-verification-service mounted at /api/v1/cv
--    → key `cverify`   (strip /api/cverify   → forward /api/v1/cv/…).
--  · decision-engine-service mounted at /api/v1/decision-engine
--    → key `decengine` (strip /api/decengine → forward /api/v1/decision-engine/…).
--  · zero-trust-policy-service mounted at /api/v1/ztp
--    → key `ztp`       (strip /api/ztp       → forward /api/v1/ztp/…).
--
-- All three keys (cverify/decengine/ztp) and slugs (continuous-verification/
-- decision-engine/zero-trust-policy) were collision-checked against existing api
-- keys, route keys and route slugs = 0 collisions (note: `decengine`→8085 is
-- DISTINCT from the FREE-tier `decision`→8095 decision-service).
--
-- SEPARATE migration (not an edit of V3..V12) so Flyway checksum validation on
-- any DB that already applied them is never broken. V1..V12 and V900 are the only
-- earlier migrations, so V13 is the next free slot. spring.flyway.out-of-order=true
-- (set since v212) lets these lower-numbered seeds apply on a gateway_db that
-- already has V900. Fully idempotent.
-- ═══════════════════════════════════════════════════════════════════════════

-- ── 1) Console tenant `default` (no-op if a prior migration created it) ──────
-- RLS: gateway_routes has ROW LEVEL SECURITY USING (tenant_id = current_setting('app.current_tenant')).
-- Set the tenant for THIS Flyway migration transaction so the seed INSERTs satisfy the policy
-- (at runtime the service sets app.current_tenant per request from the X-Tenant-Id header).
SET LOCAL app.current_tenant = 'default';

INSERT INTO tenants (tenant_id, name, plan, encryption_key_id, isolation_level, is_active)
VALUES ('default', 'Console Default Tenant', 'STANDARD', 'key-default', 'ROW', TRUE)
ON CONFLICT (tenant_id) DO UPDATE SET is_active = TRUE;

-- ── 2) One ACTIVE pass-through route per Zero-Trust service key ──────────────
INSERT INTO gateway_routes
    (id, tenant_id, name, description, type, status, path, strip_prefix,
     upstream_url, methods, priority, timeout_ms, auth_required, active, version,
     policy_ids, created_by, created_at, updated_at, published_at)
VALUES
    -- ── ENTERPRISE tier · Zero Trust · D2 (v221 — graduated working pages) ─────
    ('gw-route-cverify-default',   'default','console-cverify',   'Console → continuous-verification-service', 'PROXY','ACTIVE','/api/cverify/**',   '/api/cverify',   'http://localhost:8156','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v221',NOW(),NOW(),NOW()),
    ('gw-route-decengine-default', 'default','console-decengine', 'Console → decision-engine-service',         'PROXY','ACTIVE','/api/decengine/**', '/api/decengine', 'http://localhost:8085','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v221',NOW(),NOW(),NOW()),
    ('gw-route-ztp-default',       'default','console-ztp',       'Console → zero-trust-policy-service',       'PROXY','ACTIVE','/api/ztp/**',       '/api/ztp',       'http://localhost:8155','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v221',NOW(),NOW(),NOW())
ON CONFLICT (id) DO NOTHING;
