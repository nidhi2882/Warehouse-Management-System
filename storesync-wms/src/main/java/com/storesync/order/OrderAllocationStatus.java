package com.storesync.order;

import com.storesync.common.exception.InvalidStateException;

import java.util.EnumSet;
import java.util.Set;

public enum OrderAllocationStatus {
    PROPOSED,
    APPROVED,
    PICKED,
    SHIPPED,
    CANCELLED;

    public Set<OrderAllocationStatus> allowedNext() {
        return switch (this) {
            case PROPOSED -> EnumSet.of(APPROVED, CANCELLED);
            case APPROVED -> EnumSet.of(PICKED, CANCELLED);
            case PICKED -> EnumSet.of(SHIPPED, CANCELLED);
            case SHIPPED, CANCELLED -> EnumSet.noneOf(OrderAllocationStatus.class);
        };
    }

    public boolean canMoveTo(OrderAllocationStatus next) {
        return this == next || allowedNext().contains(next);
    }

    public void assertCanMoveTo(OrderAllocationStatus next) {
        if (next == null || !canMoveTo(next)) {
            throw new InvalidStateException("Cannot transition order allocation from " + this + " to " + next);
        }
    }
}
