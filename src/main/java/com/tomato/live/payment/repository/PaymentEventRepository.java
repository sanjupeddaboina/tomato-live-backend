package com.tomato.live.payment.repository;

import com.tomato.live.payment.entity.PaymentEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface PaymentEventRepository
        extends JpaRepository<PaymentEvent, String> {

    List<PaymentEvent> findByOrder_Id(UUID orderId);

    @Modifying
    @Query(value = """
            INSERT INTO payment_events (
                event_id,
                order_id,
                event_type,
                amount,
                received_at
            )
            VALUES (
                :eventId,
                :orderId,
                :eventType,
                :amount,
                :receivedAt
            )
            ON CONFLICT (event_id) DO NOTHING
            """, nativeQuery = true)
    int insertPaymentEventIfAbsent(
            @Param("eventId") String eventId,
            @Param("orderId") UUID orderId,
            @Param("eventType") String eventType,
            @Param("amount") BigDecimal amount,
            @Param("receivedAt") Instant receivedAt
    );
}