package com.tomato.live.dispatch.config;

public final class RabbitConstants {

    private RabbitConstants() {
    }

    // Exchange
    public static final String EXCHANGE = "tomato.x";

    // Queues
    public static final String DISPATCH_QUEUE =
            "dispatch.q";

    public static final String DISPATCH_RETRY_QUEUE =
            "dispatch.retry.q";

    public static final String OFFER_WAIT_QUEUE =
            "offer.wait.q";

    public static final String OFFER_EXPIRED_QUEUE =
            "offer.expired.q";

    public static final String DEAD_QUEUE =
            "dead.q";

    // Routing keys
    public static final String DISPATCH_ROUTING_KEY =
            "dispatch";

    public static final String RETRY_ROUTING_KEY =
            "retry";

    public static final String OFFER_WAIT_ROUTING_KEY =
            "offer.wait";

    public static final String OFFER_EXPIRED_ROUTING_KEY =
            "offer.expired";

    public static final String DEAD_ROUTING_KEY =
            "dead";
}