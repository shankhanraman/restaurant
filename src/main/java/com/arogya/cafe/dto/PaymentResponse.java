package com.arogya.cafe.dto;

import com.arogya.cafe.entity.PaymentMethod;
import com.arogya.cafe.entity.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record PaymentResponse(
        Long id,
        Long orderId,
        BigDecimal amount,
        PaymentMethod method,
        PaymentStatus status,
        String providerRef,
        Instant paidAt,
        Instant createdAt
) {
}
