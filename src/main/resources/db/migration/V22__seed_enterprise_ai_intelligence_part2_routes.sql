-- ═══════════════════════════════════════════════════════════════════════════
-- V22 — Console Gateway Routes · ENTERPRISE «AI & Intelligence» (part-2)
--
-- v230 graduates the LAST 2 of the AI & INTELLIGENCE domain
-- (security-data-platform + security-knowledge-graph) into real, working console
-- pages — completing the 4-leaf ent-ai group (machine-learning-platform + ueba were
-- done in V21/v229). Each gets the SAME data-plane pass-through that V3..V21
-- created: the console (tenant = `default`) calls gateway-runtime (:8080) under
-- /api/<svcKey>/… and the data-plane strips the 2-segment prefix and forwards to
-- the service port:
--
--     path         /api/<key>/**            (Ant predicate)
--     stripPrefix  /api/<key>               (drops /api/<key>)
--     upstream     http://localhost:<port>
--
-- Key → port:  sdp→8145 · kgraph→8139
--
-- MOUNTING (each service's @RequestMapping is sent in full by the console, so the
-- prefixes line up after the strip):
--     sdp    → /api/v1/sdp             (strip /api/sdp    → /api/v1/sdp/…)
--     kgraph → /api/v1/knowledge-graph (strip /api/kgraph → /api/v1/knowledge-graph/…)
--
-- ⚠ NOTE on security-knowledge-graph: the console menu/route slug is `knowledge-graph`
-- but the api/gateway key is `kgraph` (a valid identifier, no hyphen). The gateway
-- route prefix MUST match the api key = /api/kgraph. Keys sdp/kgraph and slugs sdp /
-- knowledge-graph were collision-checked against existing api keys, route keys and
-- route slugs = 0 collisions. This completes the 4-leaf AI & INTELLIGENCE domain.
--
-- SEPARATE migration (not an edit of V3..V21) so Flyway checksum validation on any
-- DB that already applied them is never broken. V1..V21 and V900 are the only
-- earlier migrations, so V22 is the next free slot. spring.flyway.out-of-order=true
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

-- ── 2) Two ACTIVE pass-through routes completing the AI&Intelligence domain ──
INSERT INTO gateway_routes
    (id, tenant_id, name, description, type, status, path, strip_prefix,
     upstream_url, methods, priority, timeout_ms, auth_required, active, version,
     policy_ids, created_by, created_at, updated_at, published_at)
VALUES
    -- ── ENTERPRISE tier · AI & Intelligence · part-2 (v230 — graduated pages) ──
    ('gw-route-sdp-default',    'default','console-sdp',    'Console → security-data-platform-service', 'PROXY','ACTIVE','/api/sdp/**',    '/api/sdp',    'http://localhost:8145','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v230',NOW(),NOW(),NOW()),
    ('gw-route-kgraph-default', 'default','console-kgraph', 'Console → security-knowledge-graph-service', 'PROXY','ACTIVE','/api/kgraph/**', '/api/kgraph', 'http://localhost:8139','["GET","POST","PUT","PATCH","DELETE","OPTIONS"]'::jsonb,100,30000,FALSE,TRUE,1,'[]'::jsonb,'console-v230',NOW(),NOW(),NOW())
ON CONFLICT (id) DO NOTHING;
