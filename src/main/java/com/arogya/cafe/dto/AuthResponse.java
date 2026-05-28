package com.arogya.cafe.dto;

import com.arogya.cafe.entity.Role;

public record AuthResponse(
        String token,
        String tokenType,
        long expiresInSeconds,
        Long userId,
        String email,
        String displayName,
        Role role
) {
}
