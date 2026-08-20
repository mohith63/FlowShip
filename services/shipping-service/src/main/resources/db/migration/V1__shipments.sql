CREATE TABLE shipments (
    shipment_id      UUID PRIMARY KEY,
    request_id       UUID NOT NULL,
    order_id         UUID NOT NULL,
    fulfillment_id   UUID NOT NULL,
    carrier          VARCHAR(64) NOT NULL,
    tracking_number  VARCHAR(128) NOT NULL,
    status           VARCHAR(32) NOT NULL CHECK (status IN
        ('CREATED', 'READY_FOR_PICKUP', 'IN_TRANSIT', 'OUT_FOR_DELIVERY', 'DELIVERED')),
    created_at       TIMESTAMPTZ NOT NULL,
    updated_at       TIMESTAMPTZ NOT NULL,
    version          BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_shipments_request_id UNIQUE (request_id),
    CONSTRAINT uk_shipments_fulfillment_id UNIQUE (fulfillment_id),
    CONSTRAINT uk_shipments_tracking_number UNIQUE (tracking_number)
);

CREATE INDEX idx_shipments_order_id ON shipments (order_id);
CREATE INDEX idx_shipments_status ON shipments (status);
