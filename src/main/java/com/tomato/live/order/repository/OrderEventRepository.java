package com.tomato.live.order.repository;

import com.tomato.live.order.entity.OrderEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface OrderEventRepository
        extends JpaRepository<OrderEvent, UUID> {

    List<OrderEvent> findByOrder_IdOrderByCreatedAtAsc(
            UUID orderId
    );
}