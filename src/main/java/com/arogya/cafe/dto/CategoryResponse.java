package com.arogya.cafe.dto;

import java.time.Instant;

public record CategoryResponse(
        Long id,
        String name,
        Integer sortOrder,
        Boolean active,
        Instant createdAt
) {
}
