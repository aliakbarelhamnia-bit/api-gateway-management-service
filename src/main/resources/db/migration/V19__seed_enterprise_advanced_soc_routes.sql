-- ═══════════════════════════════════════════════════════════════════════════
-- V19 — Console Gateway Routes · ENTERPRISE «Advanced SOC» (D7 part-1)
--
-- v227 graduates the first 3 of the ADVANCED SOC domain (threat-hunting + soar +
-- soa) into real, working console pages. Each gets the SAME data-plane
-- pass-through that V3..V18 created: the console (tenant = `default`) calls
-- gateway-runtime (:8080) under /api/<svcKey>/… and the data-plane strips the
-- 2-segment prefix and forwards to the service port:
--
--     path         /api/<key>/**            (Ant predicate)
--     stripPrefix  /api/<key>               (drops /api/<key>)
--     upstream     http://localhost:<port>
--
-- Key → port:  threathunt→8119 · soar→8108 · soa→8144
--
-- MOUNTING (each service's @RequestMapping is sent in full by the console, so the
-- prefixes line up after the strip):
--     threathunt → /api/v1/threat-hunting (strip /api/threathunt → /api/v1/threat-hunting/…)
--     soar       → /api/v1/soar           (strip /api/soar       → /api/v1/soar/…)
--     soa        → /api/v1/soa            (strip /api/soa        → /api/v1/soa/…)
--
-- ⚠ NOTE on threat-hunting: the console menu/route slug is `threat-hunting` but the
-- api/gateway key is `threathunt` (no hyphen) to keep the api helper name a valid
-- identifier. The gateway route prefix MUST match the api key = /api/threathunt.
-- Keys threathunt/soar/soa and slugs threat-hunting / soar / soa were
-- collision-checked against existing api keys, route keys and route slugs = 0
-- collisions. (Remaining SOC leaves spm + action stay locked until D7 part-2.)
--
-- SEPARATE migration (not an edit of V3..V18) so Flyway checksum validation on
-- any DB that already applied them is never broken. V1..V18 and V900 are the only
-- earlier migrations, so V19 is the next free slot. spring.flyway.out-of-order=true
-- (set since v212) lets this lower-numbered seed apply on a gateway_db that
-- already has V900. Fully idempotent.
-- ═══════════════════════════════════════════════════════════════════════════

-- ── 1) Console tenant `default` (no-op if a prior migration created it) ──────
-- RLS: gateway_routes has ROW LEVEL SECURITY USING (tenant_id = current_setting('app.current_tenant')).
-- Set the tenant for THIS Flyway migration transaction so the seed INSERT satisfies the policy
-- (at runtime the service sets app.current_tenant per request from the X-Tenant-Id header).
SET LOCAL app.current_tenant = 'default';

INSERT INTO tenants (tenant_id, name, plan, encryption_key_id, isolation_level, is_active)
VALUES ('default', 'Console Default Tenant', 'STANDARD', 'key-default', 'ROW', TRUE)
ON CONFLICT (tenant_id) DO UPDATE SET is_active = TRUE;

-- ── 2) Three ACTIVE pass-through routes for the advanced-SOC keys ────────────
INSERT INTO gateway_routes
    (id, tenant_id, name, description, type, status, path, strip_prefix,
     upstream_url, methods, priority, timeout_ms, auth_required, active, version,
     policy_ids, created_by, created_at, updated_at, published_at)
VALUES
    -- ── ENTERPRISE tier · Advanced SOC · D7 part-1 (v227 — graduated pages) ───
    ('gw-route-threathunt-default', 'default','console-threathunt', 'Console → threat-hunting-service', 'PROXY','ACTIVE','/api/threathunt/**', '/api/threathunt', 'http://localhost:8119','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v227',NOW(),NOW(),NOW()),
    ('gw-route-soar-default',       'default','console-soar',       'Console → soar-service', 'PROXY','ACTIVE','/api/soar/**',       '/api/soar',       'http://localhost:8108','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v227',NOW(),NOW(),NOW()),
    ('gw-route-soa-default',        'default','console-soa',        'Console → soa-service', 'PROXY','ACTIVE','/api/soa/**',        '/api/soa',        'http://localhost:8144','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v227',NOW(),NOW(),NOW())
ON CONFLICT (id) DO NOTHING;
