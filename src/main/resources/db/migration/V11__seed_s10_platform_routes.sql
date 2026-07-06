-- ═══════════════════════════════════════════════════════════════════════════
-- V11 — Console Gateway Routes · Platform (S10, FINAL)  for «Obsidian Ops»
--
-- v214 graduates the THREE BUSINESS «Platform» leaves into real working console
-- pages — the LAST step of the 10-step BUSINESS roadmap. Each gets the SAME
-- data-plane pass-through that V3..V10 created: the console (tenant = `default`)
-- calls gateway-runtime (:8080) under /api/<svcKey>/… and the data-plane strips
-- the 2-segment prefix and forwards to the service port:
--
--     path         /api/<key>/**            (Ant predicate)
--     stripPrefix  /api/<key>               (drops /api/<key>)
--     upstream     http://localhost:<port>
--
-- Keys → ports:  tenants→8132 · subscription→8133 · gwrt→8080
--
-- NAMING / mounting:
--  · tenant-management-service is mounted at /api/v1/tenants → key `tenants`
--    (strip /api/tenants → forward /api/v1/tenants/…).
--  · subscription-licensing-service is mounted at the ROOT /api/v1 (paths are
--    /api/v1/plans, /api/v1/subscriptions, /api/v1/licenses) → key `subscription`
--    (strip /api/subscription → forward /api/v1/…). The console always sends the
--    full /api/v1/… path so the prefixes line up.
--  · gateway-runtime-service IS this data-plane (:8080). It has no business API;
--    its page reads the Spring Cloud Gateway actuator. Key `gwrt` self-loops:
--    upstream = http://localhost:8080, so /api/gwrt/actuator/gateway/routes →
--    strip /api/gwrt → /actuator/gateway/routes served by the actuator on :8080
--    (the actuator handler has higher precedence than gateway routing, so there
--    is no infinite loop). The actuator returns RAW JSON (not the ApiResponse
--    envelope), which is why the console reads it via raw http, not api.<key>.
--
-- All three keys (tenants/subscription/gwrt) and slugs (tenant-management/
-- subscription-licensing/gateway-runtime) were collision-checked against existing
-- api keys, route keys and route slugs = 0 collisions.
--
-- SEPARATE migration (not an edit of V3..V10) so Flyway checksum validation on
-- any DB that already applied them is never broken. V1..V10 and V900 are the only
-- earlier migrations, so V11 is the next free slot. spring.flyway.out-of-order=true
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

-- ── 2) One ACTIVE pass-through route per Platform service key ────────────────
INSERT INTO gateway_routes
    (id, tenant_id, name, description, type, status, path, strip_prefix,
     upstream_url, methods, priority, timeout_ms, auth_required, active, version,
     policy_ids, created_by, created_at, updated_at, published_at)
VALUES
    -- ── BUSINESS tier · Platform · S10 (v214 — graduated working pages, FINAL) ─
    ('gw-route-tenants-default',      'default','console-tenants',      'Console → tenant-management-service',       'PROXY','ACTIVE','/api/tenants/**',      '/api/tenants',      'http://localhost:8132','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v214',NOW(),NOW(),NOW()),
    ('gw-route-subscription-default', 'default','console-subscription', 'Console → subscription-licensing-service',  'PROXY','ACTIVE','/api/subscription/**', '/api/subscription', 'http://localhost:8133','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v214',NOW(),NOW(),NOW()),
    ('gw-route-gwrt-default',         'default','console-gwrt',         'Console → gateway-runtime actuator (self)', 'PROXY','ACTIVE','/api/gwrt/**',         '/api/gwrt',         'http://localhost:8080','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v214',NOW(),NOW(),NOW())
ON CONFLICT (id) DO NOTHING;
