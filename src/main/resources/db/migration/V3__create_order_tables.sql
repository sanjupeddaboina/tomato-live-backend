CREATE TABLE orders (
                        id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                        customer_id UUID NOT NULL REFERENCES users(id),
                        restaurant_id UUID NOT NULL REFERENCES restaurants(id),
                        rider_id UUID REFERENCES riders(id),

                        status VARCHAR(20) NOT NULL DEFAULT 'PLACED',
                        total NUMERIC(12, 2) NOT NULL,

                        drop_lat DOUBLE PRECISION NOT NULL,
                        drop_lng DOUBLE PRECISION NOT NULL,

                        idempotency_key VARCHAR(255) NOT NULL,
                        request_hash VARCHAR(64) NOT NULL,

                        dispatch_round INTEGER NOT NULL DEFAULT 0,
                        refund_required BOOLEAN NOT NULL DEFAULT FALSE,

                        paid_at TIMESTAMPTZ,
                        promised_at TIMESTAMPTZ NOT NULL,

                        created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                        updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                        version BIGINT NOT NULL DEFAULT 0,

                        CONSTRAINT uq_orders_customer_idempotency
                            UNIQUE (customer_id, idempotency_key),

                        CONSTRAINT chk_orders_status CHECK (
                            status IN (
                                       'PLACED',
                                       'ACCEPTED',
                                       'READY',
                                       'PICKED_UP',
                                       'DELIVERED',
                                       'CANCELLED'
                                )
                            ),

                        CONSTRAINT chk_orders_total CHECK (total > 0),

                        CONSTRAINT chk_orders_drop_lat CHECK (
                            drop_lat BETWEEN -85.05112878 AND 85.05112878
                            ),

                        CONSTRAINT chk_orders_drop_lng CHECK (
                            drop_lng BETWEEN -180 AND 180
                            ),

                        CONSTRAINT chk_orders_dispatch_round CHECK (
                            dispatch_round >= 0
                            )
);

CREATE TABLE order_items (
                             id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                             order_id UUID NOT NULL REFERENCES orders(id),

                             name VARCHAR(150) NOT NULL,
                             quantity INTEGER NOT NULL,
                             unit_price NUMERIC(12, 2) NOT NULL,

                             CONSTRAINT chk_order_items_name CHECK (
                                 length(trim(name)) > 0
                                 ),

                             CONSTRAINT chk_order_items_quantity CHECK (
                                 quantity > 0
                                 ),

                             CONSTRAINT chk_order_items_price CHECK (
                                 unit_price > 0
                                 )
);

CREATE TABLE order_events (
                              id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                              order_id UUID NOT NULL REFERENCES orders(id),

                              event_type VARCHAR(50) NOT NULL,
                              from_status VARCHAR(20),
                              to_status VARCHAR(20),

                              actor_user_id UUID REFERENCES users(id),

                              description VARCHAR(500),

                              created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_orders_customer_created
    ON orders(customer_id, created_at DESC);

CREATE INDEX idx_orders_restaurant_status
    ON orders(restaurant_id, status);

CREATE INDEX idx_orders_rider_status
    ON orders(rider_id, status);

CREATE INDEX idx_orders_status_created
    ON orders(status, created_at);

CREATE INDEX idx_order_items_order
    ON order_items(order_id);

CREATE INDEX idx_order_events_order_created
    ON order_events(order_id, created_at);