package com.tomato.live.support.service;

import com.tomato.live.actor.enums.Role;
import com.tomato.live.auth.security.AuthenticatedActor;
import com.tomato.live.auth.security.AuthenticatedActorProvider;
import com.tomato.live.common.exception.BusinessException;
import com.tomato.live.common.exception.ForbiddenException;
import com.tomato.live.order.entity.Order;
import com.tomato.live.order.entity.OrderEvent;
import com.tomato.live.order.repository.OrderEventRepository;
import com.tomato.live.order.repository.OrderRepository;
import com.tomato.live.support.dto.SupportDelayDetails;
import com.tomato.live.support.dto.SupportDelayReport;
import com.tomato.live.support.enums.DelayReason;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SupportOperationsService {

    private static final int EVENT_BATCH_SIZE = 500;

    private final OrderRepository orderRepository;

    private final OrderEventRepository orderEventRepository;

    private final AuthenticatedActorProvider actorProvider;

    private final DelayClassifier delayClassifier;

    @Transactional(
            readOnly = true,
            isolation = Isolation.REPEATABLE_READ
    )
    public SupportDelayReport getDelayReport(
            Instant from,
            Instant to
    ) {

        requireAdmin();

        validateDateRange(from, to);

        // Use one evaluation timestamp for the entire report.
        Instant now = orderRepository.getDatabaseTime();

        List<Order> orders = orderRepository
                .findByCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtAscIdAsc(
                        from,
                        to
                );

        Map<DelayReason, Long> countsByReason =
                new EnumMap<>(DelayReason.class);

        // Include every classification, even when its count is zero.
        for (DelayReason reason : DelayReason.values()) {

            countsByReason.put(reason, 0L);
        }

        List<SupportDelayDetails> lateOrders =
                new ArrayList<>();

        // Retrieve events in batches to avoid one query per order
        // and excessively large SQL IN clauses.
        for (int start = 0;
             start < orders.size();
             start += EVENT_BATCH_SIZE) {

            int end = Math.min(
                    start + EVENT_BATCH_SIZE,
                    orders.size()
            );

            List<Order> batch = orders.subList(start, end);

            List<UUID> orderIds = batch.stream()
                    .map(Order::getId)
                    .toList();

            Map<UUID, List<OrderEvent>> eventsByOrder =
                    orderEventRepository
                            .findByOrder_IdInOrderByCreatedAtAsc(
                                    orderIds
                            )
                            .stream()
                            .collect(
                                    Collectors.groupingBy(
                                            event -> event
                                                    .getOrder()
                                                    .getId()
                                    )
                            );

            for (Order order : batch) {

                List<OrderEvent> events =
                        eventsByOrder.getOrDefault(
                                order.getId(),
                                List.of()
                        );

                SupportDelayDetails details =
                        delayClassifier.classify(
                                order,
                                events,
                                now
                        );

                countsByReason.merge(
                        details.delayReason(),
                        1L,
                        Long::sum
                );

                if (details.late()) {

                    lateOrders.add(details);
                }
            }
        }

        // Most delayed orders appear first.
        lateOrders.sort(
                Comparator.comparing(
                        SupportDelayDetails::delaySeconds,
                        Comparator.nullsLast(
                                Comparator.reverseOrder()
                        )
                ).thenComparing(
                        SupportDelayDetails::orderId
                )
        );

        return new SupportDelayReport(
                from,
                to,
                now,
                orders.size(),
                lateOrders.size(),
                Collections.unmodifiableMap(countsByReason),
                List.copyOf(lateOrders)
        );
    }

    private void requireAdmin() {

        AuthenticatedActor actor =
                actorProvider.getCurrentActor();

        if (actor.role() != Role.ADMIN) {

            throw new ForbiddenException(
                    "Delay reports are available only to administrators"
            );
        }
    }

    private void validateDateRange(
            Instant from,
            Instant to
    ) {

        if (from == null || to == null) {

            throw new BusinessException(
                    "INVALID_DATE_RANGE",
                    "Both from and to timestamps are required"
            );
        }

        if (!from.isBefore(to)) {

            throw new BusinessException(
                    "INVALID_DATE_RANGE",
                    "The from timestamp must be before the to timestamp"
            );
        }
    }
}