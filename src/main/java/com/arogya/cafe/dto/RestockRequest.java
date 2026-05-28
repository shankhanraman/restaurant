package com.arogya.cafe.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record RestockRequest(
        @NotNull @Positive Integer quantity,
        @Size(max = 255) String note
) {
}
