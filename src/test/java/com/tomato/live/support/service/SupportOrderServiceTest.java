package com.tomato.live.support.service;

import com.tomato.live.actor.enums.Role;
import com.tomato.live.auth.security.AuthenticatedActor;
import com.tomato.live.auth.security.AuthenticatedActorProvider;
import com.tomato.live.common.exception.ForbiddenException;
import com.tomato.live.common.exception.ResourceNotFoundException;
import com.tomato.live.order.entity.Order;
import com.tomato.live.order.enums.OrderStatus;
import com.tomato.live.order.repository.OrderEventRepository;
import com.tomato.live.order.repository.OrderRepository;
import com.tomato.live.support.dto.SupportOrderSummary;
import com.tomato.live.tracking.service.TrackingSnapshotService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SupportOrderServiceTest {

    private OrderRepository orderRepository;
    private OrderEventRepository orderEventRepository;
    private AuthenticatedActorProvider actorProvider;
    private TrackingSnapshotService trackingSnapshotService;
    private DelayClassifier delayClassifier;

    private SupportOrderService supportOrderService;

    private UUID customerId;
    private UUID anotherCustomerId;
    private UUID orderId;

    @BeforeEach
    void setUp() {

        orderRepository = mock(OrderRepository.class);
        orderEventRepository = mock(OrderEventRepository.class);
        actorProvider = mock(AuthenticatedActorProvider.class);
        trackingSnapshotService = mock(TrackingSnapshotService.class);
        delayClassifier = mock(DelayClassifier.class);

        supportOrderService = new SupportOrderService(
                orderRepository,
                orderEventRepository,
                actorProvider,
                trackingSnapshotService,
                delayClassifier
        );

        customerId = UUID.randomUUID();
        anotherCustomerId = UUID.randomUUID();
        orderId = UUID.randomUUID();

        authenticateCustomer(customerId);
    }

    private void authenticateCustomer(UUID userId) {

        when(actorProvider.getCurrentActor())
                .thenReturn(new AuthenticatedActor(
                        userId,
                        userId,
                        Role.CUSTOMER
                ));
    }

    // T7.1: List only the authenticated customer's orders.

    @Test
    void shouldListOnlyAuthenticatedCustomerOrders() {

        Order order = mock(
                Order.class,
                RETURNS_DEEP_STUBS
        );

        when(order.getId()).thenReturn(orderId);
        when(order.getStatus()).thenReturn(OrderStatus.READY);
        when(order.getRestaurant().getName())
                .thenReturn("Tomato Kitchen");
        when(order.getTotal())
                .thenReturn(new BigDecimal("220.00"));

        when(orderRepository
                .findTop20ByCustomer_IdOrderByCreatedAtDescIdDesc(
                        customerId
                ))
                .thenReturn(List.of(order));

        List<SupportOrderSummary> result =
                supportOrderService.listMyOrders();

        assertEquals(1, result.size());
        assertEquals(orderId, result.get(0).orderId());
        assertEquals("READY", result.get(0).status());

        verify(orderRepository)
                .findTop20ByCustomer_IdOrderByCreatedAtDescIdDesc(
                        customerId
                );

        verifyNoMoreInteractions(orderRepository);

        verifyNoInteractions(
                orderEventRepository,
                trackingSnapshotService,
                delayClassifier
        );
    }

    // T7.2: A customer without orders receives an empty list.

    @Test
    void shouldReturnEmptyListWhenCustomerHasNoOrders() {

        when(orderRepository
                .findTop20ByCustomer_IdOrderByCreatedAtDescIdDesc(
                        customerId
                ))
                .thenReturn(List.of());

        assertTrue(
                supportOrderService.listMyOrders().isEmpty()
        );

        verify(orderRepository)
                .findTop20ByCustomer_IdOrderByCreatedAtDescIdDesc(
                        customerId
                );

        verifyNoMoreInteractions(orderRepository);
    }

    // T7.3: Prevent access to another customer's order details.

    @Test
    void shouldRejectAnotherCustomersOrderDetails() {

        authenticateCustomer(anotherCustomerId);

        when(orderRepository.findByIdAndCustomer_Id(
                orderId,
                anotherCustomerId
        )).thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> supportOrderService.getOrder(orderId)
        );

        verify(orderRepository).findByIdAndCustomer_Id(
                orderId,
                anotherCustomerId
        );

        verifyNoMoreInteractions(orderRepository);

        verifyNoInteractions(
                trackingSnapshotService,
                orderEventRepository,
                delayClassifier
        );
    }

    // T7.4: Prevent access to another customer's timeline.

    @Test
    void shouldRejectAnotherCustomersOrderTimeline() {

        authenticateCustomer(anotherCustomerId);

        when(orderRepository.findByIdAndCustomer_Id(
                orderId,
                anotherCustomerId
        )).thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> supportOrderService.getOrderTimeline(orderId)
        );

        verify(orderRepository).findByIdAndCustomer_Id(
                orderId,
                anotherCustomerId
        );

        verifyNoMoreInteractions(orderRepository);

        verifyNoInteractions(
                orderEventRepository,
                trackingSnapshotService,
                delayClassifier
        );
    }

    // T7.5: Prevent access to another customer's delay details.

    @Test
    void shouldRejectAnotherCustomersDelayReason() {

        authenticateCustomer(anotherCustomerId);

        when(orderRepository.findByIdAndCustomer_Id(
                orderId,
                anotherCustomerId
        )).thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> supportOrderService.getDelayReason(orderId)
        );

        verify(orderRepository).findByIdAndCustomer_Id(
                orderId,
                anotherCustomerId
        );

        verifyNoMoreInteractions(orderRepository);

        verifyNoInteractions(
                orderEventRepository,
                trackingSnapshotService,
                delayClassifier
        );
    }

    // T7.6: Reject a nonexistent order.

    @Test
    void shouldRejectNonexistentOrder() {

        when(orderRepository.findByIdAndCustomer_Id(
                orderId,
                customerId
        )).thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> supportOrderService.getOrder(orderId)
        );

        verify(orderRepository).findByIdAndCustomer_Id(
                orderId,
                customerId
        );

        verifyNoMoreInteractions(orderRepository);

        verifyNoInteractions(
                orderEventRepository,
                trackingSnapshotService,
                delayClassifier
        );
    }

    // T7.7: Reject non-customer roles before accessing any data.

    @Test
    void shouldRejectNonCustomerRoles() {

        for (Role role : List.of(
                Role.ADMIN,
                Role.RESTAURANT,
                Role.RIDER
        )) {

            when(actorProvider.getCurrentActor())
                    .thenReturn(new AuthenticatedActor(
                            UUID.randomUUID(),
                            UUID.randomUUID(),
                            role
                    ));

            assertThrows(
                    ForbiddenException.class,
                    () -> supportOrderService.listMyOrders()
            );

            assertThrows(
                    ForbiddenException.class,
                    () -> supportOrderService.getOrder(orderId)
            );

            assertThrows(
                    ForbiddenException.class,
                    () -> supportOrderService.getOrderTimeline(orderId)
            );

            assertThrows(
                    ForbiddenException.class,
                    () -> supportOrderService.getDelayReason(orderId)
            );
        }

        verifyNoInteractions(
                orderRepository,
                orderEventRepository,
                trackingSnapshotService,
                delayClassifier
        );
    }
}