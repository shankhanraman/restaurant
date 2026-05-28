package com.arogya.cafe.dto;

import com.arogya.cafe.entity.StockReason;

import java.time.Instant;

public record StockMovementResponse(
        Long id,
        Long menuItemId,
        String menuItemName,
        Integer delta,
        StockReason reason,
        Long orderId,
        Long actorUserId,
        String note,
        Instant createdAt
) {
}
