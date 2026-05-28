package com.arogya.cafe.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AdjustRequest(
        @NotNull Integer delta,
        @NotBlank @Size(max = 255) String note
) {
}
