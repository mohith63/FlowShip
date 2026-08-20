CREATE TABLE shipping_requests (
    request_id UUID PRIMARY KEY,
    fulfillment_id UUID NOT NULL UNIQUE REFERENCES fulfillments (fulfillment_id),
    order_id UUID NOT NULL,
    status VARCHAR(32) NOT NULL CHECK (status IN
        ('PENDING', 'PROCESSING', 'FAILED_RETRYABLE', 'COMPLETED', 'EXHAUSTED')),
    attempt_count INTEGER NOT NULL DEFAULT 0 CHECK (attempt_count >= 0),
    next_attempt_at TIMESTAMPTZ NOT NULL,
    last_error VARCHAR(1000),
    shipment_id UUID,
    tracking_number VARCHAR(128),
    carrier VARCHAR(64),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_shipping_requests_dispatch ON shipping_requests (status, next_attempt_at);
