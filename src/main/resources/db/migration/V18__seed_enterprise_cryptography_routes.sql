-- ═══════════════════════════════════════════════════════════════════════════
-- V18 — Console Gateway Routes · ENTERPRISE «Cryptography» (D6)
--
-- v226 graduates the CRYPTOGRAPHY domain (certificate-pki + kms +
-- secrets-management) into real, working console pages. Each gets the SAME
-- data-plane pass-through that V3..V17 created: the console (tenant = `default`)
-- calls gateway-runtime (:8080) under /api/<svcKey>/… and the data-plane strips
-- the 2-segment prefix and forwards to the service port:
--
--     path         /api/<key>/**            (Ant predicate)
--     stripPrefix  /api/<key>               (drops /api/<key>)
--     upstream     http://localhost:<port>
--
-- Key → port:  pki→8130 · kms→8131 · secretsmgmt→8129
--
-- MOUNTING (each service's @RequestMapping is sent in full by the console, so the
-- prefixes line up after the strip):
--     pki         → /api/v1/pki      (strip /api/pki         → /api/v1/pki/…)
--     kms         → /api/v1/kms      (strip /api/kms         → /api/v1/kms/…)
--     secretsmgmt → /api/v1/secrets  (strip /api/secretsmgmt → /api/v1/secrets/…)
--
-- ⚠ NOTE on the secrets key: a FREE-tier console page already owns the slug
-- `secrets` / route `/secrets` (served by configuration-service), so the
-- standalone ENTERPRISE secrets-management-service is mounted under the DISTINCT
-- key `secretsmgmt` (console route `/secrets-management`). Keys pki/kms/secretsmgmt
-- and slugs pki / kms / secrets-management were collision-checked against existing
-- api keys, route keys and route slugs = 0 collisions.
--
-- SEPARATE migration (not an edit of V3..V17) so Flyway checksum validation on
-- any DB that already applied them is never broken. V1..V17 and V900 are the only
-- earlier migrations, so V18 is the next free slot. spring.flyway.out-of-order=true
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

-- ── 2) Three ACTIVE pass-through routes for the cryptography keys ────────────
INSERT INTO gateway_routes
    (id, tenant_id, name, description, type, status, path, strip_prefix,
     upstream_url, methods, priority, timeout_ms, auth_required, active, version,
     policy_ids, created_by, created_at, updated_at, published_at)
VALUES
    -- ── ENTERPRISE tier · Cryptography · D6 (v226 — graduated pages) ──────────
    ('gw-route-pki-default',         'default','console-pki',         'Console → certificate-pki-service', 'PROXY','ACTIVE','/api/pki/**',         '/api/pki',         'http://localhost:8130','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v226',NOW(),NOW(),NOW()),
    ('gw-route-kms-default',         'default','console-kms',         'Console → kms-service', 'PROXY','ACTIVE','/api/kms/**',         '/api/kms',         'http://localhost:8131','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v226',NOW(),NOW(),NOW()),
    ('gw-route-secretsmgmt-default', 'default','console-secretsmgmt', 'Console → secrets-management-service', 'PROXY','ACTIVE','/api/secretsmgmt/**', '/api/secretsmgmt', 'http://localhost:8129','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v226',NOW(),NOW(),NOW())
ON CONFLICT (id) DO NOTHING;
