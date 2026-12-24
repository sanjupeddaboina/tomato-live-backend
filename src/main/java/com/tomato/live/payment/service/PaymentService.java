package com.tomato.live.payment.service;

import com.tomato.live.common.exception.BusinessException;
import com.tomato.live.common.exception.ConflictException;
import com.tomato.live.common.exception.ResourceNotFoundException;
import com.tomato.live.order.entity.Order;
import com.tomato.live.order.entity.OrderEvent;
import com.tomato.live.order.enums.OrderStatus;
import com.tomato.live.order.repository.OrderEventRepository;
import com.tomato.live.order.repository.OrderRepository;
import com.tomato.live.payment.dto.PaymentWebhookRequest;
import com.tomato.live.payment.dto.PaymentWebhookResponse;
import com.tomato.live.payment.repository.PaymentEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.tomato.live.common.event.OrderTrackingChangedEvent;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private static final String PAYMENT_SUCCEEDED =
            "payment.succeeded";

    private final PaymentEventRepository paymentEventRepository;
    private final OrderRepository orderRepository;
    private final OrderEventRepository orderEventRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public PaymentWebhookResponse processPayment(
            PaymentWebhookRequest request) {

        if (!PAYMENT_SUCCEEDED.equals(request.type())) {
            throw new BusinessException(
                    "UNSUPPORTED_PAYMENT_EVENT",
                    "Unsupported payment event type"
            );
        }

        Order order = orderRepository
                .findByIdForUpdate(request.data().orderId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "ORDER_NOT_FOUND",
                        "Order not found"
                ));

        if (order.getTotal()
                .compareTo(request.data().amount()) != 0) {

            throw new BusinessException(
                    "PAYMENT_AMOUNT_MISMATCH",
                    "Payment amount does not match order total"
            );
        }

        Instant now = Instant.now();

        int inserted = paymentEventRepository
                .insertPaymentEventIfAbsent(
                        request.id(),
                        order.getId(),
                        request.type(),
                        request.data().amount(),
                        now
                );

        if (inserted == 0) {
            throw new ConflictException(
                    "PAYMENT_EVENT_ALREADY_PROCESSED",
                    "Payment event has already been processed"
            );
        }

        if (order.getPaidAt() != null) {
            throw new ConflictException(
                    "ORDER_ALREADY_PAID",
                    "Payment has already been recorded for this order"
            );
        }

        if (order.getStatus() != OrderStatus.PLACED
                && order.getStatus() != OrderStatus.CANCELLED) {

            throw new ConflictException(
                    "INVALID_ORDER_PAYMENT_STATE",
                    "Payment cannot be processed in the current order state"
            );
        }

        order.setPaidAt(now);

        boolean cancelled =
                order.getStatus() == OrderStatus.CANCELLED;

        if (cancelled) {
            order.setRefundRequired(true);
        }

        orderRepository.saveAndFlush(order);

        orderEventRepository.save(
                OrderEvent.builder()
                        .order(order)
                        .eventType("PAYMENT_SUCCEEDED")
                        .fromStatus(order.getStatus())
                        .toStatus(order.getStatus())
                        .description(
                                cancelled
                                        ? "Payment received for cancelled order; refund required"
                                        : "Payment successfully verified and recorded"
                        )
                        .build()
        );

        eventPublisher.publishEvent(
                new OrderTrackingChangedEvent(order.getId())
        );

        return new PaymentWebhookResponse(
                request.id(),
                order.getId(),
                "PROCESSED",
                cancelled
                        ? "Payment recorded; refund required"
                        : "Payment processed successfully"
        );
    }
}