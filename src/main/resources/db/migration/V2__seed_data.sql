-- ── API Gateway Management Service — V2 Seed Data ─────────────────

-- Default global JWT validation policy
INSERT INTO gateway_policies(id,tenant_id,name,description,type,scope,priority,
    required_roles,required_scopes,active,version,created_by,created_at,updated_at)
VALUES('gw-policy-jwt-001','tenant-001','Default JWT Validation',
    'Validates Bearer tokens on all routes','JWT_VALIDATION','GLOBAL',10,
    '[]'::jsonb,'["openid"]'::jsonb,TRUE,1,'system',NOW(),NOW())
ON CONFLICT(id) DO NOTHING;

-- Default global rate limit policy
INSERT INTO gateway_policies(id,tenant_id,name,description,type,scope,priority,
    rate_limit,rate_limit_unit,rate_limit_key,burst_capacity,active,version,created_by,created_at,updated_at)
VALUES('gw-policy-rl-001','tenant-001','Default Rate Limit',
    'Global rate limit: 10000 req/min per tenant',
    'RATE_LIMIT','GLOBAL',20,10000,'MINUTE','TENANT',20000,TRUE,1,'system',NOW(),NOW())
ON CONFLICT(id) DO NOTHING;

-- Default actuator health route (not auth-required)
INSERT INTO gateway_routes(id,tenant_id,name,description,type,status,path,
    upstream_url,timeout_ms,auth_required,active,version,policy_ids,created_by,created_at,updated_at)
VALUES('gw-route-health-001','tenant-001','Health Check Route',
    'Pass-through for actuator health endpoints','PROXY','ACTIVE','/actuator/health',
    'http://localhost:8125',5000,FALSE,TRUE,1,'[]'::jsonb,'system',NOW(),NOW())
ON CONFLICT(id) DO NOTHING;
