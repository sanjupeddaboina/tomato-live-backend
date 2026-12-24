package com.tomato.live.support.service;

import com.tomato.live.actor.enums.Role;
import com.tomato.live.auth.security.AuthenticatedActorProvider;
import com.tomato.live.common.exception.ForbiddenException;
import com.tomato.live.support.dto.SupportAskRequest;
import com.tomato.live.support.dto.SupportAskResponse;
import com.tomato.live.support.dto.SupportDelayDetails;
import com.tomato.live.support.dto.SupportOrderDetails;
import com.tomato.live.support.dto.SupportOrderSummary;
import com.tomato.live.support.dto.SupportOrderTimeline;
import com.tomato.live.support.prompt.SupportSystemPrompt;
import com.tomato.live.support.tool.OrderTools;

import lombok.extern.slf4j.Slf4j;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import com.tomato.live.support.enums.DelayReason;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
public class SupportAiService {

    private static final Pattern UUID_PATTERN = Pattern.compile(
            "(?i)\\b[0-9a-f]{8}-[0-9a-f]{4}-"
                    + "[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\b"
    );

    private final ChatClient supportChatClient;
    private final OrderTools orderTools;
    private final SupportOrderService supportOrderService;
    private final AuthenticatedActorProvider actorProvider;

    public SupportAiService(
            @Qualifier("supportChatClient")
            ChatClient supportChatClient,
            OrderTools orderTools,
            SupportOrderService supportOrderService,
            AuthenticatedActorProvider actorProvider
    ) {
        this.supportChatClient = supportChatClient;
        this.orderTools = orderTools;
        this.supportOrderService = supportOrderService;
        this.actorProvider = actorProvider;
    }

    public SupportAskResponse generateAnswer(
            SupportAskRequest request
    ) {

        requireCustomer();

        List<UUID> mentionedIds = UUID_PATTERN
                .matcher(request.question())
                .results()
                .map(result -> UUID.fromString(result.group()))
                .distinct()
                .toList();

        UUID selectedOrderId = request.orderId();

        // Explicit order IDs must belong to the customer.
        if (selectedOrderId != null) {
            supportOrderService.getOrder(selectedOrderId);
        }

        if (mentionedIds.size() > 1) {
            return emptyResponse(
                    "Please ask about one order at a time."
            );
        }

        if (mentionedIds.size() == 1) {

            UUID mentionedId = mentionedIds.get(0);

            if (selectedOrderId != null
                    && !selectedOrderId.equals(mentionedId)) {

                return emptyResponse(
                        "The order IDs do not match. "
                                + "Please select one order."
                );
            }

            if (selectedOrderId == null) {

                supportOrderService.getOrder(mentionedId);

                selectedOrderId = mentionedId;
            }
        }

        RequestTools tools = new RequestTools(
                orderTools,
                selectedOrderId
        );

        boolean providerFailed = false;

        try {

            supportChatClient
                    .prompt()
                    .system(
                            SupportSystemPrompt.SYSTEM_PROMPT
                                    + """

                            Use listMyOrders for recent-order
                            list requests.

                            If the customer has multiple orders
                            and has not selected an order ID,
                            do not guess which order they mean.

                            For unrelated questions or requests
                            to modify an order, do not call tools.

                            The application constructs the final
                            response from verified tool results.
                            """
                    )
                    .user(buildUserMessage(
                            request.question(),
                            selectedOrderId
                    ))
                    .tools(tools)
                    .call()
                    .content();

        } catch (RuntimeException ex) {

            providerFailed = true;

            Throwable rootCause = ex;

            while (rootCause.getCause() != null
                    && rootCause.getCause() != rootCause) {

                rootCause = rootCause.getCause();
            }

            log.error(
                    "AI support execution failed. "
                            + "Fallback enabled. "
                            + "Exception type: {}. "
                            + "Root cause type: {}",
                    ex.getClass().getName(),
                    rootCause.getClass().getName()
            );

            log.debug("AI support failure diagnostic details", ex);
        }

        // Model-generated prose is intentionally not returned.
        if (tools.orderRequested) {

            if (tools.selectedOrderId != null) {

                return buildOrderResponse(
                        tools.selectedOrderId,
                        tools.timelineRequested
                );
            }

            return resolveOrder(tools);
        }

        if (tools.listRequested) {

            return buildOrderListResponse(
                    tools.getRecentOrders(),
                    false
            );
        }

        if (providerFailed) {

            return buildFallback(
                    request.question(),
                    selectedOrderId
            );
        }

        return emptyResponse(
                "I can help with order status, delivery estimates, "
                        + "delay reasons and order history. "
                        + "I cannot modify or cancel orders."
        );
    }

    private SupportAskResponse resolveOrder(
            RequestTools tools
    ) {

        List<SupportOrderSummary> orders =
                tools.getRecentOrders();

        if (orders.isEmpty()) {

            return emptyResponse(
                    "You do not have any recent orders."
            );
        }

        if (orders.size() > 1) {

            return buildOrderListResponse(orders, true);
        }

        return buildOrderResponse(
                orders.get(0).orderId(),
                tools.timelineRequested
        );
    }

    private SupportAskResponse buildOrderResponse(
            UUID orderId,
            boolean includeTimeline
    ) {

        SupportOrderService.SupportSnapshot snapshot =
                supportOrderService.getSupportSnapshot(orderId);

        SupportOrderDetails details = snapshot.details();

        SupportDelayDetails delay = snapshot.delay();

        String status = details.order().status();

        boolean consistentStatus =
                status.equals(delay.status());

        StringBuilder answer = new StringBuilder();

        if (consistentStatus && delay.late()) {

            answer.append(
                    "I'm sorry that your order has taken "
                            + "longer than expected. "
            );
        }

        answer.append(statusMessage(details));

        boolean activeOrder =
                !"DELIVERED".equals(status)
                        && !"CANCELLED".equals(status);

        if (activeOrder) {

            if (details.etaSeconds() != null) {

                long minutes = (long) Math.ceil(
                        details.etaSeconds() / 60.0
                );

                answer.append(
                                "\n\nThe current estimated delivery time is "
                        ).append(minutes)
                        .append(minutes == 1 ? " minute." : " minutes.");

                answer.append(
                        " This estimate may change as your "
                                + "order progresses."
                );

            } else {

                answer.append(
                        "\n\nWe're currently unable to provide "
                                + "a reliable delivery estimate."
                );
            }
        }

        if (consistentStatus) {

            if (delay.late()) {

                answer.append("\n\n")
                        .append(customerFriendlyDelayMessage(delay));

                if (delay.delaySeconds() != null) {

                    answer.append(" Your order is approximately ")
                            .append(formatDuration(delay.delaySeconds()))
                            .append(" past its promised delivery time.");
                }

                answer.append(
                        "\n\nThank you for your patience "
                                + "and understanding."
                );

            } else if (
                    delay.delayReason() == DelayReason.ON_TIME
            ) {

                answer.append(
                        "\n\nYour order is currently within "
                                + "its promised delivery time."
                );
            }

        } else {

            answer.append(
                    "\n\nWe're currently unable to confirm "
                            + "the delay information."
            );
        }

        if (includeTimeline) {

            SupportOrderTimeline timeline =
                    supportOrderService.getOrderTimeline(orderId);

            answer.append("\n\nHere is your recorded order history:");

            if (timeline.events().isEmpty()) {

                answer.append("\nNo recorded events are available.");

            } else {

                timeline.events().forEach(event -> answer
                        .append("\n")
                        .append(event.createdAt())
                        .append(" - ")
                        .append(event.eventType()));
            }
        }

        return new SupportAskResponse(
                answer.toString(),
                orderId,
                status,
                consistentStatus ? delay.delayReason() : null,
                details.etaSeconds()
        );
    }

    private String statusMessage(
            SupportOrderDetails details
    ) {

        return switch (details.order().status()) {

            case "PLACED" -> details.order().paidAt() == null
                    ? "Your order has been placed. "
                    + "We're currently waiting for "
                    + "payment confirmation."
                    : "Your order has been placed successfully "
                    + "and your payment has been confirmed.";

            case "ACCEPTED" ->
                    "The restaurant has accepted your order.";

            case "READY" -> details.riderAssigned()
                    ? "Your food is ready, and a delivery "
                    + "partner has been assigned to your order."
                    : "Your food is ready, and we're currently "
                    + "waiting for a delivery partner "
                    + "to be assigned.";

            case "PICKED_UP" ->
                    "Your delivery partner has picked up "
                            + "your order and is on the way.";

            case "DELIVERED" ->
                    "Your order has been successfully delivered. "
                            + "We hope you enjoy your meal!";

            case "CANCELLED" ->
                    "Your order has been cancelled.";

            default ->
                    "The current recorded status of your order is "
                            + details.order().status() + ".";
        };
    }

    private String customerFriendlyDelayMessage(
            SupportDelayDetails delay
    ) {

        return switch (delay.delayReason()) {

            case PAYMENT_DELAY ->
                    "The payment confirmation stage "
                            + "took longer than expected.";

            case KITCHEN_DELAY ->
                    "The restaurant preparation stage "
                            + "took longer than expected.";

            case NO_RIDER_AVAILABLE ->
                    "The available order records indicate "
                            + "that limited delivery partner availability "
                            + "contributed to the delay.";

            case OFFERS_TIMED_OUT ->
                    "The available order records indicate "
                            + "that delivery requests were not accepted "
                            + "within the expected time.";

            case RIDER_DELAY ->
                    "The pickup and delivery stage "
                            + "took longer than expected.";

            case UNKNOWN ->
                    "Unfortunately, we're unable to confirm "
                            + "the exact reason for the delay "
                            + "from the available order information.";

            case ON_TIME, NOT_APPLICABLE ->
                    "We're currently unable to confirm "
                            + "a specific delay reason.";
        };
    }

    private String formatDuration(long totalSeconds) {

        long minutes = totalSeconds / 60;

        long hours = minutes / 60;

        long remainingMinutes = minutes % 60;

        if (hours > 0) {

            String duration = hours
                    + (hours == 1 ? " hour" : " hours");

            if (remainingMinutes > 0) {

                duration += " and " + remainingMinutes
                        + (remainingMinutes == 1
                        ? " minute" : " minutes");
            }

            return duration;
        }

        if (minutes > 0) {

            return minutes
                    + (minutes == 1 ? " minute" : " minutes");
        }

        return "less than a minute";
    }

    private SupportAskResponse buildOrderListResponse(
            List<SupportOrderSummary> orders,
            boolean selectionRequired
    ) {

        if (orders.isEmpty()) {

            return emptyResponse(
                    "You do not have any recent orders."
            );
        }

        StringBuilder answer = new StringBuilder(
                selectionRequired
                        ? "Please select the order you need help with:"
                        : "Here are your recent orders:"
        );

        for (SupportOrderSummary order : orders) {

            answer.append("\nOrder ID: ")
                    .append(order.orderId())
                    .append(" | Restaurant: ")
                    .append(order.restaurantName())
                    .append(" | Status: ")
                    .append(order.status());
        }

        return emptyResponse(answer.toString());
    }

    private SupportAskResponse buildFallback(
            String question,
            UUID selectedOrderId
    ) {

        String normalized = question
                .trim()
                .toLowerCase(Locale.ROOT);

        // Conservative fallback for recognized read-only questions.
        boolean timelineQuestion =
                normalized.startsWith("show my order history")
                        || normalized.startsWith("show order history")
                        || normalized.startsWith("what happened to my order");

        boolean statusQuestion =
                normalized.startsWith("where is my order")
                        || normalized.startsWith("what is my order status")
                        || normalized.startsWith("why is my order late")
                        || normalized.startsWith("why is my order delayed")
                        || normalized.startsWith("when will my order arrive")
                        || normalized.startsWith("how long until my order");

        boolean listQuestion =
                normalized.equals("show my orders")
                        || normalized.equals("list my orders")
                        || normalized.equals("show my recent orders");

        if (listQuestion) {

            return buildOrderListResponse(
                    supportOrderService.listMyOrders(),
                    false
            );
        }

        if (!statusQuestion && !timelineQuestion) {

            return emptyResponse(
                    "AI support is temporarily unavailable. "
                            + "Please try again shortly."
            );
        }

        if (selectedOrderId != null) {

            return buildOrderResponse(
                    selectedOrderId,
                    timelineQuestion
            );
        }

        List<SupportOrderSummary> orders =
                supportOrderService.listMyOrders();

        if (orders.size() == 1) {

            return buildOrderResponse(
                    orders.get(0).orderId(),
                    timelineQuestion
            );
        }

        return buildOrderListResponse(orders, true);
    }

    private SupportAskResponse emptyResponse(
            String answer
    ) {

        return new SupportAskResponse(
                answer,
                null,
                null,
                null,
                null
        );
    }

    private String buildUserMessage(
            String question,
            UUID selectedOrderId
    ) {

        if (selectedOrderId == null) {
            return question;
        }

        return """
                Selected order ID: %s

                Customer question:
                %s
                """.formatted(
                selectedOrderId,
                question
        );
    }

    private void requireCustomer() {

        if (actorProvider.getCurrentActor().role()
                != Role.CUSTOMER) {

            throw new ForbiddenException(
                    "AI support is available only to customers"
            );
        }
    }

    public static final class RequestTools {

        private final OrderTools delegate;

        private final UUID selectedOrderId;

        private List<SupportOrderSummary> recentOrders;

        private boolean orderRequested;

        private boolean listRequested;

        private boolean timelineRequested;

        public RequestTools(
                OrderTools delegate,
                UUID selectedOrderId
        ) {

            this.delegate = delegate;
            this.selectedOrderId = selectedOrderId;
        }

        @Tool(
                name = "listMyOrders",
                description = """
                        Retrieves the authenticated customer's
                        recent orders.

                        Use to identify an order when no order ID
                        was supplied, or to list recent orders.

                        Never guess an order when multiple orders
                        are available.
                        """
        )
        public List<SupportOrderSummary> listMyOrders() {

            listRequested = true;

            List<SupportOrderSummary> result = getRecentOrders();

            log.info("AI tool executed successfully: listMyOrders");

            return result;
        }

        @Tool(
                name = "getOrder",
                description = """
                        Retrieves verified order status,
                        rider assignment and delivery estimate.

                        Use for order status and ETA questions.
                        """
        )
        public SupportOrderDetails getOrder(
                @ToolParam(description = "Customer order UUID")
                UUID orderId
        ) {

            orderRequested = true;

            UUID authorizedId = resolveAuthorizedId(orderId);

            SupportOrderDetails result =
                    delegate.getOrder(authorizedId);

            log.info("AI tool executed successfully: getOrder");

            return result;
        }

        @Tool(
                name = "getOrderTimeline",
                description = """
                        Retrieves verified historical order events.
                        Use for order history questions.
                        """
        )
        public SupportOrderTimeline getOrderTimeline(
                @ToolParam(description = "Customer order UUID")
                UUID orderId
        ) {

            orderRequested = true;
            timelineRequested = true;

            UUID authorizedId = resolveAuthorizedId(orderId);

            SupportOrderTimeline result =
                    delegate.getOrderTimeline(authorizedId);

            log.info("AI tool executed successfully: getOrderTimeline");

            return result;
        }

        @Tool(
                name = "getDelayReason",
                description = """
                        Retrieves the backend-calculated delay
                        reason, duration and explanation.

                        Use for late-order questions.

                        Never invent or override the backend
                        classification.
                        """
        )
        public SupportDelayDetails getDelayReason(
                @ToolParam(description = "Customer order UUID")
                UUID orderId
        ) {

            orderRequested = true;

            UUID authorizedId = resolveAuthorizedId(orderId);

            SupportDelayDetails result =
                    delegate.getDelayReason(authorizedId);

            log.info("AI tool executed successfully: getDelayReason");

            return result;
        }

        private List<SupportOrderSummary> getRecentOrders() {

            if (recentOrders == null) {

                recentOrders = delegate.listMyOrders();
            }

            return recentOrders;
        }

        private UUID resolveAuthorizedId(UUID requestedId) {

            if (requestedId == null) {

                throw new IllegalArgumentException(
                        "Order ID is required"
                );
            }

            if (selectedOrderId != null) {

                if (!selectedOrderId.equals(requestedId)) {

                    throw new IllegalArgumentException(
                            "Order ID does not match selected order"
                    );
                }

                return selectedOrderId;
            }

            List<SupportOrderSummary> orders =
                    getRecentOrders();

            if (orders.size() != 1) {

                throw new IllegalArgumentException(
                        "Customer must select an order"
                );
            }

            UUID onlyOrderId = orders.get(0).orderId();

            if (!onlyOrderId.equals(requestedId)) {

                throw new IllegalArgumentException(
                        "Requested order does not match "
                                + "the customer's order"
                );
            }

            return onlyOrderId;
        }
    }
}