package com.arogya.cafe.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record MenuItemRequest(
        @NotNull Long categoryId,
        @NotBlank @Size(max = 120) String name,
        @Size(max = 10_000) String description,
        @NotNull @DecimalMin(value = "0.00") @Digits(integer = 8, fraction = 2) BigDecimal price,
        Boolean available,
        Boolean trackStock,
        @PositiveOrZero Integer lowStockThreshold
) {
}
