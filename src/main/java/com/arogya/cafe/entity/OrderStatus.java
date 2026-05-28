package com.arogya.cafe.entity;

import java.util.Map;
import java.util.Set;

public enum OrderStatus {
    PLACED,
    ACCEPTED,
    PREPARING,
    READY,
    SERVED,
    CANCELLED;

    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED = Map.of(
            PLACED,    Set.of(ACCEPTED, CANCELLED),
            ACCEPTED,  Set.of(PREPARING, CANCELLED),
            PREPARING, Set.of(READY, CANCELLED),
            READY,     Set.of(SERVED),
            SERVED,    Set.of(),
            CANCELLED, Set.of()
    );

    public boolean canTransitionTo(OrderStatus next) {
        return ALLOWED.get(this).contains(next);
    }

    public boolean isTerminal() {
        return this == SERVED || this == CANCELLED;
    }
}
