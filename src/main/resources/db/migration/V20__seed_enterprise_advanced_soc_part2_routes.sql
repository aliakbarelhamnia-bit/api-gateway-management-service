-- ═══════════════════════════════════════════════════════════════════════════
-- V20 — Console Gateway Routes · ENTERPRISE «Advanced SOC» (D7 part-2)
--
-- v228 graduates the LAST 2 of the ADVANCED SOC domain (security-posture-management
-- + action) into real, working console pages — completing the ent-soc group
-- (threat-hunting + soar + soa were done in V19/v227). Each gets the SAME
-- data-plane pass-through that V3..V19 created: the console (tenant = `default`)
-- calls gateway-runtime (:8080) under /api/<svcKey>/… and the data-plane strips
-- the 2-segment prefix and forwards to the service port:
--
--     path         /api/<key>/**            (Ant predicate)
--     stripPrefix  /api/<key>               (drops /api/<key>)
--     upstream     http://localhost:<port>
--
-- Key → port:  spm→8157 · action→8113
--
-- MOUNTING (each service's @RequestMapping is sent in full by the console, so the
-- prefixes line up after the strip):
--     spm    → /api/v1/spm     (strip /api/spm    → /api/v1/spm/…)
--     action → /api/v1/actions (strip /api/action → /api/v1/actions/…)
--
-- NOTE: action's @RequestMapping base is /api/v1/actions (plural) and console route
-- is /actions, but the api/gateway key is the singular `action`; the gateway route
-- prefix MUST match the api key = /api/action. Keys spm/action and slugs spm /
-- actions were collision-checked against existing api keys, route keys and route
-- slugs = 0 collisions. This completes the 5-leaf ADVANCED SOC domain.
--
-- SEPARATE migration (not an edit of V3..V19) so Flyway checksum validation on
-- any DB that already applied them is never broken. V1..V19 and V900 are the only
-- earlier migrations, so V20 is the next free slot. spring.flyway.out-of-order=true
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

-- ── 2) Two ACTIVE pass-through routes completing the advanced-SOC domain ─────
INSERT INTO gateway_routes
    (id, tenant_id, name, description, type, status, path, strip_prefix,
     upstream_url, methods, priority, timeout_ms, auth_required, active, version,
     policy_ids, created_by, created_at, updated_at, published_at)
VALUES
    -- ── ENTERPRISE tier · Advanced SOC · D7 part-2 (v228 — graduated pages) ───
    ('gw-route-spm-default',    'default','console-spm',    'Console → security-posture-management-service', 'PROXY','ACTIVE','/api/spm/**',    '/api/spm',    'http://localhost:8157','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v228',NOW(),NOW(),NOW()),
    ('gw-route-action-default', 'default','console-action', 'Console → action-service', 'PROXY','ACTIVE','/api/action/**', '/api/action', 'http://localhost:8113','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v228',NOW(),NOW(),NOW())
ON CONFLICT (id) DO NOTHING;
