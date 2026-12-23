ALTER TABLE orders
    ADD COLUMN next_dispatch_at TIMESTAMPTZ;

CREATE TABLE rider_offers (
                              id UUID PRIMARY KEY,

                              order_id UUID NOT NULL
                                  REFERENCES orders(id),

                              rider_id UUID NOT NULL
                                  REFERENCES riders(id),

                              status VARCHAR(20) NOT NULL
                                  CHECK (status IN (
                                                    'PENDING',
                                                    'ACCEPTED',
                                                    'EXPIRED',
                                                    'CANCELLED'
                                      )),

                              dispatch_round INTEGER NOT NULL
                                  CHECK (dispatch_round >= 0),

                              created_at TIMESTAMPTZ NOT NULL
                                  DEFAULT clock_timestamp(),

                              expires_at TIMESTAMPTZ NOT NULL,

                              accepted_at TIMESTAMPTZ,

                              resolved_at TIMESTAMPTZ,

                              CONSTRAINT chk_offer_expiration
                                  CHECK (expires_at > created_at),

                              CONSTRAINT chk_offer_accepted_at
                                  CHECK (
                                      status <> 'ACCEPTED'
                                          OR accepted_at IS NOT NULL
                                      ),

                              CONSTRAINT chk_offer_resolution
                                  CHECK (
                                      (status = 'PENDING' AND resolved_at IS NULL)
                                          OR
                                      (status <> 'PENDING' AND resolved_at IS NOT NULL)
                                      )
);

CREATE UNIQUE INDEX uq_rider_offers_pending_order
    ON rider_offers(order_id)
    WHERE status = 'PENDING';

CREATE UNIQUE INDEX uq_rider_offers_accepted_order
    ON rider_offers(order_id)
    WHERE status = 'ACCEPTED';

CREATE UNIQUE INDEX uq_rider_offers_round
    ON rider_offers(order_id, rider_id, dispatch_round);

CREATE INDEX idx_rider_offers_pending_rider
    ON rider_offers(rider_id, expires_at)
    WHERE status = 'PENDING';

CREATE INDEX idx_rider_offers_expiration
    ON rider_offers(expires_at)
    WHERE status = 'PENDING';

CREATE INDEX idx_rider_offers_order
    ON rider_offers(order_id);

CREATE INDEX idx_orders_dispatch_waiting
    ON orders(next_dispatch_at, created_at)
    WHERE status = 'READY'
      AND rider_id IS NULL;


CREATE TABLE outbox_events (
                               id UUID PRIMARY KEY,

                               event_type VARCHAR(40) NOT NULL
                                   CHECK (event_type IN (
                                                         'DISPATCH_ORDER',
                                                         'RETRY_DISPATCH',
                                                         'EXPIRE_OFFER'
                                       )),

                               aggregate_id UUID NOT NULL,

                               created_at TIMESTAMPTZ NOT NULL
                                                         DEFAULT clock_timestamp(),

                               available_at TIMESTAMPTZ NOT NULL
                                                         DEFAULT clock_timestamp(),

                               published_at TIMESTAMPTZ,

                               attempts INTEGER NOT NULL DEFAULT 0
                                   CHECK (attempts >= 0),

                               last_error VARCHAR(1000)
);

CREATE INDEX idx_outbox_events_unpublished
    ON outbox_events(available_at, created_at)
    WHERE published_at IS NULL;