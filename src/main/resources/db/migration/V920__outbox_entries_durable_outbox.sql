-- Durable transactional outbox (kernel-outbox / JdbcOutboxStore).
-- The CommandBus appends here in the same tx as the command; the relay forwards to Kafka.
CREATE TABLE IF NOT EXISTS outbox_entries (
    id             VARCHAR(36)  PRIMARY KEY,
    aggregate_type VARCHAR(150),
    aggregate_id   VARCHAR(150),
    event_type     VARCHAR(200),
    tenant_id      VARCHAR(100),
    correlation_id VARCHAR(100),
    payload_json   JSONB,
    occurred_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    status         VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    published_at   TIMESTAMPTZ
);

-- Relay reads oldest PENDING rows; this index keeps that scan cheap.
CREATE INDEX IF NOT EXISTS idx_outbox_entries_pending
    ON outbox_entries (status, occurred_at);
