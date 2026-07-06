-- ═══════════════════════════════════════════════════════════════════════════
-- V21 — Console Gateway Routes · ENTERPRISE «AI & Intelligence» (part-1)
--
-- v229 graduates the first 2 of the AI & INTELLIGENCE domain
-- (machine-learning-platform + ueba) into real, working console pages. Each gets
-- the SAME data-plane pass-through that V3..V20 created: the console
-- (tenant = `default`) calls gateway-runtime (:8080) under /api/<svcKey>/… and the
-- data-plane strips the 2-segment prefix and forwards to the service port:
--
--     path         /api/<key>/**            (Ant predicate)
--     stripPrefix  /api/<key>               (drops /api/<key>)
--     upstream     http://localhost:<port>
--
-- Key → port:  mlplatform→8140 · ueba→8118
--
-- MOUNTING (each service's @RequestMapping is sent in full by the console, so the
-- prefixes line up after the strip):
--     mlplatform → /api/v1/ml-platform (strip /api/mlplatform → /api/v1/ml-platform/…)
--     ueba       → /api/v1/ueba        (strip /api/ueba       → /api/v1/ueba/…)
--
-- ⚠ NOTE on machine-learning-platform: the console menu/route slug is `ml-platform`
-- but the api/gateway key is `mlplatform` (no hyphen) to keep the api helper name a
-- valid identifier. The gateway route prefix MUST match the api key = /api/mlplatform.
-- Keys mlplatform/ueba and slugs ml-platform / ueba were collision-checked against
-- existing api keys, route keys and route slugs = 0 collisions. (Remaining
-- AI&INTELLIGENCE leaves security-data-platform + security-knowledge-graph stay
-- locked until part-2.)
--
-- SEPARATE migration (not an edit of V3..V20) so Flyway checksum validation on any
-- DB that already applied them is never broken. V1..V20 and V900 are the only
-- earlier migrations, so V21 is the next free slot. spring.flyway.out-of-order=true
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

-- ── 2) Two ACTIVE pass-through routes for the AI&Intelligence part-1 keys ─────
INSERT INTO gateway_routes
    (id, tenant_id, name, description, type, status, path, strip_prefix,
     upstream_url, methods, priority, timeout_ms, auth_required, active, version,
     policy_ids, created_by, created_at, updated_at, published_at)
VALUES
    -- ── ENTERPRISE tier · AI & Intelligence · part-1 (v229 — graduated pages) ──
    ('gw-route-mlplatform-default', 'default','console-mlplatform', 'Console → machine-learning-platform-service', 'PROXY','ACTIVE','/api/mlplatform/**', '/api/mlplatform', 'http://localhost:8140','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v229',NOW(),NOW(),NOW()),
    ('gw-route-ueba-default',       'default','console-ueba',       'Console → ueba-service', 'PROXY','ACTIVE','/api/ueba/**',       '/api/ueba',       'http://localhost:8118','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v229',NOW(),NOW(),NOW())
ON CONFLICT (id) DO NOTHING;
