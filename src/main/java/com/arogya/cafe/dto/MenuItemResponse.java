package com.arogya.cafe.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record MenuItemResponse(
        Long id,
        Long categoryId,
        String categoryName,
        String name,
        String description,
        BigDecimal price,
        Boolean available,
        Boolean trackStock,
        Integer stockQuantity,
        Integer lowStockThreshold,
        Instant createdAt,
        Instant updatedAt
) {
}
