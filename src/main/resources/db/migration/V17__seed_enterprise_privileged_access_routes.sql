-- ═══════════════════════════════════════════════════════════════════════════
-- V17 — Console Gateway Routes · ENTERPRISE «Privileged Access» (D5)
--
-- v225 graduates the PRIVILEGED ACCESS domain (pam-service + jit-service) into
-- real, working console pages. Each gets the SAME data-plane pass-through that
-- V3..V16 created: the console (tenant = `default`) calls gateway-runtime (:8080)
-- under /api/<svcKey>/… and the data-plane strips the 2-segment prefix and
-- forwards to the service port:
--
--     path         /api/<key>/**            (Ant predicate)
--     stripPrefix  /api/<key>               (drops /api/<key>)
--     upstream     http://localhost:<port>
--
-- Key → port:  pam→8151 · jit→8152
--
-- MOUNTING (each service's @RequestMapping is sent in full by the console, so the
-- prefixes line up after the strip):
--     pam → /api/v1/pam   (strip /api/pam → /api/v1/pam/…)
--     jit → /api/v1/jit   (strip /api/jit → /api/v1/jit/…)
--
-- Keys pam/jit and slugs pam / jit were collision-checked against existing api
-- keys, route keys and route slugs = 0 collisions.
--
-- SEPARATE migration (not an edit of V3..V16) so Flyway checksum validation on
-- any DB that already applied them is never broken. V1..V16 and V900 are the only
-- earlier migrations, so V17 is the next free slot. spring.flyway.out-of-order=true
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

-- ── 2) Two ACTIVE pass-through routes for the privileged-access keys ─────────
INSERT INTO gateway_routes
    (id, tenant_id, name, description, type, status, path, strip_prefix,
     upstream_url, methods, priority, timeout_ms, auth_required, active, version,
     policy_ids, created_by, created_at, updated_at, published_at)
VALUES
    -- ── ENTERPRISE tier · Privileged Access · D5 (v225 — graduated pages) ─────
    ('gw-route-pam-default', 'default','console-pam', 'Console → pam-service', 'PROXY','ACTIVE','/api/pam/**', '/api/pam', 'http://localhost:8151','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v225',NOW(),NOW(),NOW()),
    ('gw-route-jit-default', 'default','console-jit', 'Console → jit-service', 'PROXY','ACTIVE','/api/jit/**', '/api/jit', 'http://localhost:8152','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v225',NOW(),NOW(),NOW())
ON CONFLICT (id) DO NOTHING;
