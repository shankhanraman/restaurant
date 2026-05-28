package com.arogya.cafe.dto;

import com.arogya.cafe.entity.PaymentMethod;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PaymentRequest(
        @NotNull PaymentMethod method,
        @Size(max = 120) String providerRef
) {
}
