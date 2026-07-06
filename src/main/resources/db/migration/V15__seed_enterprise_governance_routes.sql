-- ═══════════════════════════════════════════════════════════════════════════
-- V15 — Console Gateway Routes · ENTERPRISE «Governance Premium» (D4 · part 1)
--
-- v223 graduates the FIRST THREE leaves of the GOVERNANCE PREMIUM domain into
-- real, working console pages. Each gets the SAME data-plane pass-through that
-- V3..V14 created: the console (tenant = `default`) calls gateway-runtime (:8080)
-- under /api/<svcKey>/… and the data-plane strips the 2-segment prefix and
-- forwards to the service port:
--
--     path         /api/<key>/**            (Ant predicate)
--     stripPrefix  /api/<key>               (drops /api/<key>)
--     upstream     http://localhost:<port>
--
-- Key → port:  accesscert→8150 · dag→8154 · edb→8161
--
-- MOUNTING (each service's @RequestMapping is sent in full by the console, so the
-- prefixes line up after the strip):
--     accesscert → /api/v1/access-cert   (strip /api/accesscert → /api/v1/access-cert/…)
--     dag        → /api/v1/dag           (strip /api/dag        → /api/v1/dag/…)
--     edb        → /api/v1/edb           (strip /api/edb        → /api/v1/edb/…)
--
-- Keys accesscert/dag/edb and slugs access-certification / data-access-governance /
-- executive-security-dashboard were collision-checked against existing api keys,
-- route keys and route slugs = 0 collisions.
--
-- The remaining two GOVERNANCE PREMIUM services (iga-service, privacy-data-
-- governance-service) stay LOCKED teasers until v224 (D4 part 2).
--
-- SEPARATE migration (not an edit of V3..V14) so Flyway checksum validation on
-- any DB that already applied them is never broken. V1..V14 and V900 are the only
-- earlier migrations, so V15 is the next free slot. spring.flyway.out-of-order=true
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

-- ── 2) Three ACTIVE pass-through routes for the governance service keys ──────
INSERT INTO gateway_routes
    (id, tenant_id, name, description, type, status, path, strip_prefix,
     upstream_url, methods, priority, timeout_ms, auth_required, active, version,
     policy_ids, created_by, created_at, updated_at, published_at)
VALUES
    -- ── ENTERPRISE tier · Governance Premium · D4 part-1 (v223 — graduated pages) ─
    ('gw-route-accesscert-default', 'default','console-accesscert', 'Console → access-certification-service', 'PROXY','ACTIVE','/api/accesscert/**', '/api/accesscert', 'http://localhost:8150','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v223',NOW(),NOW(),NOW()),
    ('gw-route-dag-default',        'default','console-dag',        'Console → data-access-governance-service', 'PROXY','ACTIVE','/api/dag/**',        '/api/dag',        'http://localhost:8154','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v223',NOW(),NOW(),NOW()),
    ('gw-route-edb-default',        'default','console-edb',        'Console → executive-security-dashboard-service', 'PROXY','ACTIVE','/api/edb/**',        '/api/edb',        'http://localhost:8161','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v223',NOW(),NOW(),NOW())
ON CONFLICT (id) DO NOTHING;
