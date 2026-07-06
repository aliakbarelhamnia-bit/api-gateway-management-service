-- ═══════════════════════════════════════════════════════════════════════════
-- V23 — Console Gateway Routes · ENTERPRISE «Enterprise Integration»
--
-- v231 graduates the ENTERPRISE INTEGRATION domain
-- (cmdb-integration + data-lake-integration) into real, working console pages —
-- completing the 2-leaf ent-integration group. Each gets the SAME data-plane
-- pass-through that V3..V22 created: the console (tenant = `default`) calls
-- gateway-runtime (:8080) under /api/<svcKey>/… and the data-plane strips the
-- 2-segment prefix and forwards to the service port:
--
--     path         /api/<key>/**            (Ant predicate)
--     stripPrefix  /api/<key>               (drops /api/<key>)
--     upstream     http://localhost:<port>
--
-- Key → port:  cmdb→8138 · datalake→8116
--
-- MOUNTING (each service's @RequestMapping is sent in full by the console, so the
-- prefixes line up after the strip):
--     cmdb     → /api/v1/cmdb      (strip /api/cmdb     → /api/v1/cmdb/…)
--     datalake → /api/v1/data-lake (strip /api/datalake → /api/v1/data-lake/…)
--
-- ⚠ NOTE on data-lake-integration: the console menu/route slug is `data-lake` but
-- the api/gateway key is `datalake` (a valid identifier, no hyphen). The gateway
-- route prefix MUST match the api key = /api/datalake. Keys cmdb/datalake and slugs
-- cmdb / data-lake were collision-checked against existing api keys, route keys and
-- route slugs = 0 collisions. This completes the ENTERPRISE INTEGRATION domain.
--
-- SEPARATE migration (not an edit of V3..V22) so Flyway checksum validation on any
-- DB that already applied them is never broken. V1..V22 and V900 are the only
-- earlier migrations, so V23 is the next free slot. spring.flyway.out-of-order=true
-- (set since v212) lets this lower-numbered seed apply on a gateway_db that already
-- has V900. Fully idempotent.
-- ═══════════════════════════════════════════════════════════════════════════

-- ── 1) Console tenant `default` (no-op if a prior migration created it) ──────
-- RLS: gateway_routes has ROW LEVEL SECURITY USING (tenant_id = current_setting('app.current_tenant')).
-- Set the tenant for THIS Flyway migration transaction so the seed INSERT satisfies the policy
-- (at runtime the service sets app.current_tenant per request from the X-Tenant-Id header).
SET LOCAL app.current_tenant = 'default';

INSERT INTO tenants (tenant_id, name, plan, encryption_key_id, isolation_level, is_active)
VALUES ('default', 'Console Default Tenant', 'STANDARD', 'key-default', 'ROW', TRUE)
ON CONFLICT (tenant_id) DO UPDATE SET is_active = TRUE;

-- ── 2) Two ACTIVE pass-through routes completing the Enterprise Integration domain ──
INSERT INTO gateway_routes
    (id, tenant_id, name, description, type, status, path, strip_prefix,
     upstream_url, methods, priority, timeout_ms, auth_required, active, version,
     policy_ids, created_by, created_at, updated_at, published_at)
VALUES
    -- ── ENTERPRISE tier · Enterprise Integration (v231 — graduated pages) ──
    ('gw-route-cmdb-default',     'default','console-cmdb',     'Console → cmdb-integration-service', 'PROXY','ACTIVE','/api/cmdb/**',     '/api/cmdb',     'http://localhost:8138','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v231',NOW(),NOW(),NOW()),
    ('gw-route-datalake-default', 'default','console-datalake', 'Console → data-lake-integration-service', 'PROXY','ACTIVE','/api/datalake/**', '/api/datalake', 'http://localhost:8116','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v231',NOW(),NOW(),NOW())
ON CONFLICT (id) DO NOTHING;
