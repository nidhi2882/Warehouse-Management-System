package com.storesync.order;

import com.storesync.common.exception.InvalidStateException;

import java.util.EnumSet;
import java.util.Set;

public enum SalesOrderItemStatus {
    PENDING,
    PROPOSED,
    NEEDS_MANUAL,
    APPROVED,
    PICKED,
    SHIPPED,
    CANCELLED;

    public Set<SalesOrderItemStatus> allowedNext() {
        return switch (this) {
            case PENDING -> EnumSet.of(PROPOSED, NEEDS_MANUAL, CANCELLED);
            case NEEDS_MANUAL -> EnumSet.of(PROPOSED, CANCELLED);
            case PROPOSED -> EnumSet.of(APPROVED, NEEDS_MANUAL, CANCELLED);
            case APPROVED -> EnumSet.of(PICKED, CANCELLED);
            case PICKED -> EnumSet.of(SHIPPED, CANCELLED);
            case SHIPPED, CANCELLED -> EnumSet.noneOf(SalesOrderItemStatus.class);
        };
    }

    public boolean canMoveTo(SalesOrderItemStatus next) {
        return this == next || allowedNext().contains(next);
    }

    public void assertCanMoveTo(SalesOrderItemStatus next) {
        if (next == null || !canMoveTo(next)) {
            throw new InvalidStateException("Cannot transition sales order item from " + this + " to " + next);
        }
    }
}
