package com.arogya.cafe.security;

import com.arogya.cafe.entity.Role;

public record AuthenticatedPrincipal(Long userId, String email, Role role) {
}
