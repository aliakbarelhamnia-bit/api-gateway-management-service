-- ══════════════════════════════════════════════════════════════════
-- API Gateway Management Service — V1 Initial Schema
-- ══════════════════════════════════════════════════════════════════

-- ── Gateway Routes ────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS gateway_routes (
    id                          VARCHAR(36)   PRIMARY KEY,
    tenant_id                   VARCHAR(100)  NOT NULL,
    name                        VARCHAR(200)  NOT NULL,
    description                 TEXT,

    -- Route type & status
    type                        VARCHAR(20)   NOT NULL DEFAULT 'PROXY',  -- PROXY|REDIRECT|AGGREGATE|MOCK
    status                      VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',  -- DRAFT|ACTIVE|SUSPENDED|DEPRECATED

    -- Matching predicates
    path                        VARCHAR(500)  NOT NULL,          -- /api/v1/users/**
    host                        VARCHAR(300),                    -- api.example.com (optional)
    methods                     JSONB         NOT NULL DEFAULT '[]',  -- [GET,POST]
    match_headers               JSONB         NOT NULL DEFAULT '{}',
    match_query_params          JSONB         NOT NULL DEFAULT '{}',
    priority                    INTEGER       NOT NULL DEFAULT 100,

    -- Upstream target
    upstream_url                VARCHAR(1000),                   -- http://service:port
    upstream_path               VARCHAR(500),                    -- rewrite path
    strip_prefix                VARCHAR(200),                    -- strip before forwarding
    upstream_urls               JSONB         NOT NULL DEFAULT '[]',  -- load balancing pool
    load_balancing_policy       VARCHAR(30),                     -- ROUND_ROBIN|LEAST_CONN|IP_HASH

    -- Traffic management
    rate_limit_rpm              BIGINT,                          -- requests/minute
    rate_limit_rps              BIGINT,                          -- requests/second
    timeout_ms                  BIGINT        DEFAULT 30000,     -- upstream timeout (ms)
    retry_attempts              INTEGER       DEFAULT 0,
    retry_delay_ms              BIGINT,

    -- Circuit breaker
    cb_failure_rate_threshold   INTEGER,                         -- % failures to open
    cb_wait_duration_seconds    INTEGER,                         -- seconds before half-open

    -- Security
    auth_required               BOOLEAN       NOT NULL DEFAULT TRUE,
    required_roles              JSONB         NOT NULL DEFAULT '[]',
    required_scopes             JSONB         NOT NULL DEFAULT '[]',
    cors_enabled                BOOLEAN       NOT NULL DEFAULT FALSE,
    tls_required                BOOLEAN       NOT NULL DEFAULT TRUE,
    csrf_protection             BOOLEAN       NOT NULL DEFAULT FALSE,

    -- Header transformation
    add_request_headers         JSONB         NOT NULL DEFAULT '{}',
    add_response_headers        JSONB         NOT NULL DEFAULT '{}',
    remove_request_headers      JSONB         NOT NULL DEFAULT '[]',

    -- Attached policies
    policy_ids                  JSONB         NOT NULL DEFAULT '[]',

    -- Status & versioning
    active                      BOOLEAN       NOT NULL DEFAULT FALSE,
    version                     INTEGER       NOT NULL DEFAULT 1,

    -- Denormalized stats (updated by ingest endpoint)
    requests_total              BIGINT        DEFAULT 0,
    requests_last_hour          BIGINT        DEFAULT 0,
    error_rate_percent          DOUBLE PRECISION DEFAULT 0.0,
    avg_latency_ms              BIGINT,
    last_request_at             TIMESTAMPTZ,
    published_at                TIMESTAMPTZ,

    -- Metadata
    created_by                  VARCHAR(200),
    created_at                  TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    updated_at                  TIMESTAMPTZ
);

CREATE UNIQUE INDEX idx_gw_route_name      ON gateway_routes(name, tenant_id);
CREATE INDEX idx_gw_route_tenant_status   ON gateway_routes(tenant_id, status, priority ASC);
CREATE INDEX idx_gw_route_active          ON gateway_routes(tenant_id, active, priority ASC)
    WHERE active = TRUE;
CREATE INDEX idx_gw_route_path            ON gateway_routes(tenant_id, path);
CREATE INDEX idx_gw_route_updated         ON gateway_routes(tenant_id, updated_at DESC);
-- GIN index for policy ID lookup
CREATE INDEX idx_gw_route_policies        ON gateway_routes USING GIN(policy_ids);

-- ── Gateway Policies ──────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS gateway_policies (
    id                          VARCHAR(36)   PRIMARY KEY,
    tenant_id                   VARCHAR(100)  NOT NULL,
    name                        VARCHAR(200)  NOT NULL,
    description                 TEXT,

    type                        VARCHAR(30)   NOT NULL,  -- JWT_VALIDATION|RATE_LIMIT|CIRCUIT_BREAKER...
    scope                       VARCHAR(20)   NOT NULL DEFAULT 'ROUTE',  -- GLOBAL|ROUTE|TENANT

    priority                    INTEGER       NOT NULL DEFAULT 50,
    route_ids                   JSONB         NOT NULL DEFAULT '[]',
    path_patterns               JSONB         NOT NULL DEFAULT '[]',

    -- Rate limit config
    rate_limit                  BIGINT,
    rate_limit_unit             VARCHAR(10),             -- SECOND|MINUTE|HOUR|DAY
    rate_limit_key              VARCHAR(20),             -- TENANT|IP|USER|API_KEY
    burst_capacity              BIGINT,

    -- Circuit breaker config
    failure_rate_threshold      INTEGER,                 -- % to open CB
    slow_call_rate_threshold    INTEGER,
    slow_call_duration_ms       BIGINT,
    wait_duration_in_open_state INTEGER,                 -- seconds before half-open
    permitted_calls_in_half_open INTEGER,
    minimum_number_of_calls     INTEGER,

    -- JWT/Auth config
    jwt_issuer                  VARCHAR(500),
    jwt_audience                VARCHAR(300),
    jwt_required_claims         JSONB         NOT NULL DEFAULT '[]',
    required_roles              JSONB         NOT NULL DEFAULT '[]',
    required_scopes             JSONB         NOT NULL DEFAULT '[]',

    -- IP filtering
    ip_list                     JSONB         NOT NULL DEFAULT '[]',  -- CIDR list
    ip_list_type                VARCHAR(10),             -- ALLOWLIST|BLOCKLIST

    -- API Key
    api_key_header              VARCHAR(100),
    api_key_source              VARCHAR(20),             -- HEADER|QUERY_PARAM|COOKIE

    -- CORS config
    cors_allowed_origins        JSONB         NOT NULL DEFAULT '[]',
    cors_allowed_methods        JSONB         NOT NULL DEFAULT '[]',
    cors_allowed_headers        JSONB         NOT NULL DEFAULT '[]',
    cors_allow_credentials      BOOLEAN       DEFAULT FALSE,
    cors_max_age                BIGINT,

    -- Cache config
    cache_ttl_seconds           BIGINT,
    cache_vary_headers          JSONB         NOT NULL DEFAULT '[]',
    cache_by_tenant             BOOLEAN       DEFAULT FALSE,

    -- Generic config
    config                      JSONB         NOT NULL DEFAULT '{}',

    active                      BOOLEAN       NOT NULL DEFAULT TRUE,
    version                     INTEGER       NOT NULL DEFAULT 1,

    created_by                  VARCHAR(200),
    created_at                  TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    updated_at                  TIMESTAMPTZ
);

CREATE UNIQUE INDEX idx_gw_policy_name     ON gateway_policies(name, tenant_id);
CREATE INDEX idx_gw_policy_tenant_type    ON gateway_policies(tenant_id, type, priority ASC);
CREATE INDEX idx_gw_policy_active         ON gateway_policies(tenant_id, active, priority ASC)
    WHERE active = TRUE;
CREATE INDEX idx_gw_policy_scope          ON gateway_policies(tenant_id, scope);
-- GIN for route_ids lookup
CREATE INDEX idx_gw_policy_routes         ON gateway_policies USING GIN(route_ids);

-- ── Gateway Traffic Stats (time-series) ──────────────────────────
CREATE TABLE IF NOT EXISTS gateway_traffic_stats (
    id                          VARCHAR(36)   PRIMARY KEY,
    tenant_id                   VARCHAR(100)  NOT NULL,
    route_id                    VARCHAR(36),
    route_name                  VARCHAR(200),

    -- Request counters
    request_count               BIGINT        DEFAULT 0,
    success_count               BIGINT        DEFAULT 0,
    client_errors               BIGINT        DEFAULT 0,   -- 4xx
    server_errors               BIGINT        DEFAULT 0,   -- 5xx
    rate_limited_count          BIGINT        DEFAULT 0,
    blocked_count               BIGINT        DEFAULT 0,
    upstream_timeouts           BIGINT        DEFAULT 0,
    circuit_breaker_trips       BIGINT        DEFAULT 0,

    -- Latency (milliseconds)
    latency_p50_ms              DOUBLE PRECISION,
    latency_p95_ms              DOUBLE PRECISION,
    latency_p99_ms              DOUBLE PRECISION,
    latency_avg_ms              DOUBLE PRECISION,

    -- Throughput
    requests_per_second         DOUBLE PRECISION,
    bytes_in                    BIGINT        DEFAULT 0,
    bytes_out                   BIGINT        DEFAULT 0,

    -- Time bucket
    bucket_start                TIMESTAMPTZ   NOT NULL,
    bucket_end                  TIMESTAMPTZ,
    window_size                 VARCHAR(10)   NOT NULL DEFAULT 'MINUTE',  -- MINUTE|HOUR|DAY

    collected_at                TIMESTAMPTZ   NOT NULL DEFAULT NOW()
);

-- Unique per route + bucket (upsert-safe)
CREATE UNIQUE INDEX idx_gw_traffic_bucket
    ON gateway_traffic_stats(tenant_id, route_id, bucket_start, window_size)
    WHERE route_id IS NOT NULL;

CREATE INDEX idx_gw_traffic_tenant_time   ON gateway_traffic_stats(tenant_id, bucket_start DESC);
CREATE INDEX idx_gw_traffic_route_time    ON gateway_traffic_stats(route_id, tenant_id, bucket_start DESC)
    WHERE route_id IS NOT NULL;
CREATE INDEX idx_gw_traffic_cleanup ON gateway_traffic_stats(bucket_start);

-- ── Row Level Security ────────────────────────────────────────────
ALTER TABLE gateway_routes        ENABLE ROW LEVEL SECURITY;
ALTER TABLE gateway_policies      ENABLE ROW LEVEL SECURITY;
ALTER TABLE gateway_traffic_stats ENABLE ROW LEVEL SECURITY;

CREATE POLICY gw_routes_rls ON gateway_routes
    USING (tenant_id = current_setting('app.current_tenant', true));
CREATE POLICY gw_policies_rls ON gateway_policies
    USING (tenant_id = current_setting('app.current_tenant', true));
CREATE POLICY gw_traffic_rls ON gateway_traffic_stats
    USING (tenant_id = current_setting('app.current_tenant', true));
