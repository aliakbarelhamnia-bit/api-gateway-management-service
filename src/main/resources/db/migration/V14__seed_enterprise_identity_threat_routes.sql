-- ═══════════════════════════════════════════════════════════════════════════
-- V14 — Console Gateway Route · ENTERPRISE «Identity Threat Protection» (D3)
--
-- v222 graduates the THIRD ENTERPRISE domain — IDENTITY THREAT PROTECTION — into
-- a real, working console page. Its single leaf gets the SAME data-plane
-- pass-through that V3..V13 created: the console (tenant = `default`) calls
-- gateway-runtime (:8080) under /api/<svcKey>/… and the data-plane strips the
-- 2-segment prefix and forwards to the service port:
--
--     path         /api/<key>/**            (Ant predicate)
--     stripPrefix  /api/<key>               (drops /api/<key>)
--     upstream     http://localhost:<port>
--
-- Key → port:  itdr→8163
--
-- MOUNTING: identity-threat-detection-service is mounted at /api/v1/itdr
--   → key `itdr` (strip /api/itdr → forward /api/v1/itdr/…). The console always
--   sends the FULL service-local path so the prefixes line up after the strip.
--
-- Key `itdr` and slug `identity-threat-detection` were collision-checked against
-- existing api keys, route keys and route slugs = 0 collisions.
--
-- SEPARATE migration (not an edit of V3..V13) so Flyway checksum validation on
-- any DB that already applied them is never broken. V1..V13 and V900 are the only
-- earlier migrations, so V14 is the next free slot. spring.flyway.out-of-order=true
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

-- ── 2) One ACTIVE pass-through route for the ITDR service key ────────────────
INSERT INTO gateway_routes
    (id, tenant_id, name, description, type, status, path, strip_prefix,
     upstream_url, methods, priority, timeout_ms, auth_required, active, version,
     policy_ids, created_by, created_at, updated_at, published_at)
VALUES
    -- ── ENTERPRISE tier · Identity Threat Protection · D3 (v222 — graduated page) ─
    ('gw-route-itdr-default', 'default','console-itdr', 'Console → identity-threat-detection-service', 'PROXY','ACTIVE','/api/itdr/**', '/api/itdr', 'http://localhost:8163','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v222',NOW(),NOW(),NOW())
ON CONFLICT (id) DO NOTHING;
