CREATE TABLE payment_events (
                                event_id VARCHAR(255) PRIMARY KEY,

                                order_id UUID NOT NULL,

                                event_type VARCHAR(100) NOT NULL,

                                amount NUMERIC(12, 2) NOT NULL,

                                received_at TIMESTAMP WITH TIME ZONE
                                    NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                CONSTRAINT fk_payment_events_order
                                    FOREIGN KEY (order_id) REFERENCES orders(id),

                                CONSTRAINT chk_payment_events_amount
                                    CHECK (amount > 0)
);

CREATE INDEX idx_payment_events_order_id
    ON payment_events(order_id);