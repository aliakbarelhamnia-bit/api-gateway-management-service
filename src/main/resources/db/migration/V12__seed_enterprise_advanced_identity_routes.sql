-- ═══════════════════════════════════════════════════════════════════════════
-- V12 — Console Gateway Routes · ENTERPRISE «Advanced Identity» (D1)  «Obsidian Ops»
--
-- v220 graduates the FIRST ENTERPRISE domain — ADVANCED IDENTITY — into real,
-- working console pages. Each leaf gets the SAME data-plane pass-through that
-- V3..V11 created for FREE/BUSINESS: the console (tenant = `default`) calls
-- gateway-runtime (:8080) under /api/<svcKey>/… and the data-plane strips the
-- 2-segment prefix and forwards to the service port:
--
--     path         /api/<key>/**            (Ant predicate)
--     stripPrefix  /api/<key>               (drops /api/<key>)
--     upstream     http://localhost:<port>
--
-- Keys → ports:  idintel→8083 · statesess→8114
--
-- MOUNTING (the console always sends the FULL service-local path, so prefixes
-- line up after the 2-segment strip):
--  · identity-intelligence-service is mounted at /api/v1/identity-intelligence
--    → key `idintel` (strip /api/idintel → forward /api/v1/identity-intelligence/…).
--  · state-session-service is mounted at /api/v1/state-session
--    → key `statesess` (strip /api/statesess → forward /api/v1/state-session/…).
--
-- Both keys (idintel/statesess) and slugs (identity-intelligence/state-session)
-- were collision-checked against existing api keys, route keys and route slugs
-- = 0 collisions (note: distinct from existing `identity`→identity-service and
-- `session`→session-service, which are different services on different ports).
--
-- SEPARATE migration (not an edit of V3..V11) so Flyway checksum validation on
-- any DB that already applied them is never broken. V1..V11 and V900 are the only
-- earlier migrations, so V12 is the next free slot. spring.flyway.out-of-order=true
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

-- ── 2) One ACTIVE pass-through route per Advanced-Identity service key ───────
INSERT INTO gateway_routes
    (id, tenant_id, name, description, type, status, path, strip_prefix,
     upstream_url, methods, priority, timeout_ms, auth_required, active, version,
     policy_ids, created_by, created_at, updated_at, published_at)
VALUES
    -- ── ENTERPRISE tier · Advanced Identity · D1 (v220 — graduated working pages) ─
    ('gw-route-idintel-default',   'default','console-idintel',   'Console → identity-intelligence-service', 'PROXY','ACTIVE','/api/idintel/**',   '/api/idintel',   'http://localhost:8083','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v220',NOW(),NOW(),NOW()),
    ('gw-route-statesess-default', 'default','console-statesess', 'Console → state-session-service',         'PROXY','ACTIVE','/api/statesess/**', '/api/statesess', 'http://localhost:8114','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v220',NOW(),NOW(),NOW())
ON CONFLICT (id) DO NOTHING;
