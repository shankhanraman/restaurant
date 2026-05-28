package com.arogya.cafe.event;

import com.arogya.cafe.entity.OrderStatus;

import java.time.Instant;

public record OrderStateChangedEvent(
        Long orderId,
        Long orderNumber,
        Long customerId,
        OrderStatus previousStatus,
        OrderStatus newStatus,
        Instant occurredAt
) {
}
