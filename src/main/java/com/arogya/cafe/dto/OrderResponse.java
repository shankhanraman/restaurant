package com.arogya.cafe.dto;

import com.arogya.cafe.entity.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record OrderResponse(
        Long id,
        Long orderNumber,
        Long customerId,
        OrderStatus status,
        BigDecimal subtotal,
        BigDecimal tax,
        BigDecimal total,
        Instant placedAt,
        Instant acceptedAt,
        Instant readyAt,
        Instant servedAt,
        Instant cancelledAt,
        String cancelReason,
        List<OrderItemResponse> items
) {
}
