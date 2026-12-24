package com.tomato.live.support.tool;

import com.tomato.live.support.dto.SupportDelayDetails;
import com.tomato.live.support.dto.SupportOrderDetails;
import com.tomato.live.support.dto.SupportOrderSummary;
import com.tomato.live.support.dto.SupportOrderTimeline;
import com.tomato.live.support.service.SupportOrderService;

import lombok.RequiredArgsConstructor;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class OrderTools {

    private final SupportOrderService supportOrderService;

    @Tool(
            name = "listMyOrders",
            description = """
                    Retrieves the authenticated customer's
                    20 most recent orders.

                    Use this tool when the customer has not
                    provided an order ID or wants to identify
                    one of their recent orders.

                    Only orders belonging to the authenticated
                    customer are returned.

                    Never invent order IDs or order details.
                    """
    )
    public List<SupportOrderSummary> listMyOrders() {

        return supportOrderService.listMyOrders();
    }

    @Tool(
            name = "getOrder",
            description = """
                    Retrieves the current details of an order
                    belonging to the authenticated customer.

                    Returns the actual order status, restaurant,
                    total amount, payment timestamp, promised
                    delivery time, rider assignment information,
                    live location availability and current ETA.

                    Use this tool to answer questions such as
                    where an order is, whether a rider has been
                    assigned and when delivery is expected.

                    Use only an order ID provided by the customer
                    or returned by listMyOrders.

                    Never invent an order status, rider location
                    or estimated delivery time.

                    A missing ETA means the estimate is
                    currently unavailable.
                    """
    )
    public SupportOrderDetails getOrder(

            @ToolParam(
                    description = """
                            UUID of the customer's order,
                            provided by the customer or obtained
                            from listMyOrders.
                            """
            )
            UUID orderId
    ) {

        return supportOrderService.getOrder(orderId);
    }

    @Tool(
            name = "getOrderTimeline",
            description = """
                    Retrieves the recorded historical events
                    of an order belonging to the authenticated
                    customer.

                    Returns actual event types, status
                    transitions and event timestamps.

                    Use this tool to explain what has happened
                    during the order lifecycle.

                    Historical events must not be interpreted
                    as the current order status.

                    Use getOrder for the current status and
                    getDelayReason for delay classification.

                    Never invent missing events or timestamps.
                    """
    )
    public SupportOrderTimeline getOrderTimeline(

            @ToolParam(
                    description = """
                            UUID of the customer's order,
                            provided by the customer or obtained
                            from listMyOrders.
                            """
            )
            UUID orderId
    ) {

        return supportOrderService.getOrderTimeline(orderId);
    }

    @Tool(
            name = "getDelayReason",
            description = """
                    Retrieves the backend-calculated delay
                    classification for an order belonging
                    to the authenticated customer.

                    Use this tool when the customer asks
                    why their order is late, whether their
                    order is delayed, or what caused a delay.

                    Returns the actual order status,
                    lateness indicator, delay reason,
                    delay duration in seconds, promised
                    delivery timestamp, evaluation timestamp
                    and a rule-based explanation.

                    Possible delay reasons are:

                    ON_TIME:
                    The order has not exceeded its promised
                    delivery time, or was delivered on time.

                    PAYMENT_DELAY:
                    Payment waiting was the largest measured
                    stage overrun.

                    KITCHEN_DELAY:
                    Restaurant acceptance or food preparation
                    exceeded its expected duration and was
                    the dominant measured stage overrun.

                    NO_RIDER_AVAILABLE:
                    Recorded dispatch evidence indicates
                    difficulty finding an eligible rider.

                    OFFERS_TIMED_OUT:
                    Recorded rider offer expirations were
                    the dominant measured assignment-delay
                    evidence.

                    RIDER_DELAY:
                    Rider pickup and delivery exceeded
                    the estimated stage duration.

                    UNKNOWN:
                    Available evidence is insufficient
                    to establish a reliable classification.

                    NOT_APPLICABLE:
                    Delay classification does not apply
                    to the cancelled order.

                    Always use the returned delay reason
                    and explanation.

                    Never invent a delay reason or override
                    the backend classification.

                    Do not blame an individual rider,
                    restaurant or customer without evidence.

                    If the reason is UNKNOWN, explain that
                    sufficient information is unavailable.

                    A null delay duration means lateness
                    could not be established or does not apply.

                    A false lateness indicator with UNKNOWN
                    must not be presented as confirmed
                    on-time delivery.

                    Do not treat delay duration as the
                    remaining estimated delivery time.

                    Use getOrder to retrieve the current ETA.
                    """
    )
    public SupportDelayDetails getDelayReason(

            @ToolParam(
                    description = """
                            UUID of the customer's order,
                            provided by the customer or obtained
                            from listMyOrders.
                            """
            )
            UUID orderId
    ) {

        return supportOrderService.getDelayReason(orderId);
    }
}