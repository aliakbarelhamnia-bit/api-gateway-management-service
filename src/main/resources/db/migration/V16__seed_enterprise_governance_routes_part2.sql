-- ═══════════════════════════════════════════════════════════════════════════
-- V16 — Console Gateway Routes · ENTERPRISE «Governance Premium» (D4 · part 2)
--
-- v224 completes the GOVERNANCE PREMIUM domain: the LAST TWO leaves (IGA and
-- Privacy & Data Governance) graduate into real, working console pages. Each
-- gets the SAME data-plane pass-through that V3..V15 created: the console
-- (tenant = `default`) calls gateway-runtime (:8080) under /api/<svcKey>/… and
-- the data-plane strips the 2-segment prefix and forwards to the service port:
--
--     path         /api/<key>/**            (Ant predicate)
--     stripPrefix  /api/<key>               (drops /api/<key>)
--     upstream     http://localhost:<port>
--
-- Key → port:  iga→8149 · privacy→8128
--
-- MOUNTING (each service's @RequestMapping is sent in full by the console, so the
-- prefixes line up after the strip):
--     iga     → /api/v1/iga       (strip /api/iga     → /api/v1/iga/…)
--     privacy → /api/v1/privacy   (strip /api/privacy → /api/v1/privacy/…)
--
-- Keys iga/privacy and slugs iga / privacy-data-governance were collision-checked
-- against existing api keys, route keys and route slugs = 0 collisions.
--
-- With this migration ALL FIVE GOVERNANCE PREMIUM services are working pages.
--
-- SEPARATE migration (not an edit of V3..V15) so Flyway checksum validation on
-- any DB that already applied them is never broken. V1..V15 and V900 are the only
-- earlier migrations, so V16 is the next free slot. spring.flyway.out-of-order=true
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

-- ── 2) Two ACTIVE pass-through routes for the remaining governance keys ──────
INSERT INTO gateway_routes
    (id, tenant_id, name, description, type, status, path, strip_prefix,
     upstream_url, methods, priority, timeout_ms, auth_required, active, version,
     policy_ids, created_by, created_at, updated_at, published_at)
VALUES
    -- ── ENTERPRISE tier · Governance Premium · D4 part-2 (v224 — graduated pages) ─
    ('gw-route-iga-default',     'default','console-iga',     'Console → iga-service', 'PROXY','ACTIVE','/api/iga/**',     '/api/iga',     'http://localhost:8149','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v224',NOW(),NOW(),NOW()),
    ('gw-route-privacy-default', 'default','console-privacy', 'Console → privacy-data-governance-service', 'PROXY','ACTIVE','/api/privacy/**', '/api/privacy', 'http://localhost:8128','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v224',NOW(),NOW(),NOW())
ON CONFLICT (id) DO NOTHING;
