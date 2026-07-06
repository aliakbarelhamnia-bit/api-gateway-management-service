-- ═══════════════════════════════════════════════════════════════════════════
-- V24 — Console Gateway Routes · ENTERPRISE «Enterprise Platform» (FINAL DOMAIN)
--
-- v232 graduates the ENTERPRISE PLATFORM domain
-- (external-partner-access + global-tenant-federation + multi-region-control-plane)
-- into real, working console pages — completing the 3-leaf ent-platform group AND
-- ALL ENTERPRISE-tier domains. Each gets the SAME data-plane pass-through that
-- V3..V23 created: the console (tenant = `default`) calls gateway-runtime (:8080)
-- under /api/<svcKey>/… and the data-plane strips the 2-segment prefix and forwards
-- to the service port:
--
--     path         /api/<key>/**            (Ant predicate)
--     stripPrefix  /api/<key>               (drops /api/<key>)
--     upstream     http://localhost:<port>
--
-- Key → port:  epa→8160 · gtf→8148 · mrcp→8147
--
-- MOUNTING (each service's @RequestMapping is sent in full by the console, so the
-- prefixes line up after the strip):
--     epa  → /api/v1/epa  (strip /api/epa  → /api/v1/epa/…)
--     gtf  → /api/v1/gtf  (strip /api/gtf  → /api/v1/gtf/…)
--     mrcp → /api/v1/mrcp (strip /api/mrcp → /api/v1/mrcp/…)
--
-- All three console keys equal their service abbreviations (epa/gtf/mrcp), are valid
-- identifiers, and match their menu/route slugs 1:1 — collision-checked against
-- existing api keys, route keys and route slugs = 0 collisions. This completes the
-- ENTERPRISE PLATFORM domain and the entire ENTERPRISE tier.
--
-- SEPARATE migration (not an edit of V3..V23) so Flyway checksum validation on any
-- DB that already applied them is never broken. V1..V23 and V900 are the only
-- earlier migrations, so V24 is the next free slot. spring.flyway.out-of-order=true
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

-- ── 2) Three ACTIVE pass-through routes completing the Enterprise Platform domain ──
INSERT INTO gateway_routes
    (id, tenant_id, name, description, type, status, path, strip_prefix,
     upstream_url, methods, priority, timeout_ms, auth_required, active, version,
     policy_ids, created_by, created_at, updated_at, published_at)
VALUES
    -- ── ENTERPRISE tier · Enterprise Platform (v232 — graduated pages, FINAL) ──
    ('gw-route-epa-default',  'default','console-epa',  'Console → external-partner-access-service', 'PROXY','ACTIVE','/api/epa/**',  '/api/epa',  'http://localhost:8160','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v232',NOW(),NOW(),NOW()),
    ('gw-route-gtf-default',  'default','console-gtf',  'Console → global-tenant-federation-service', 'PROXY','ACTIVE','/api/gtf/**',  '/api/gtf',  'http://localhost:8148','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v232',NOW(),NOW(),NOW()),
    ('gw-route-mrcp-default', 'default','console-mrcp', 'Console → multi-region-control-plane-service', 'PROXY','ACTIVE','/api/mrcp/**', '/api/mrcp', 'http://localhost:8147','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v232',NOW(),NOW(),NOW())
ON CONFLICT (id) DO NOTHING;
