package com.storesync.order;

import com.storesync.common.exception.InvalidStateException;

import java.util.EnumSet;
import java.util.Set;

public enum SalesOrderStatus {
    NEW,
    NEEDS_REVIEW,
    PROPOSED,
    APPROVED,
    PICKING,
    PACKED,
    READY_TO_SHIP,
    SHIPPED,
    CANCELLED;

    public Set<SalesOrderStatus> allowedNext() {
        return switch (this) {
            case NEW -> EnumSet.of(PROPOSED, NEEDS_REVIEW, CANCELLED);
            case NEEDS_REVIEW -> EnumSet.of(PROPOSED, CANCELLED);
            case PROPOSED -> EnumSet.of(APPROVED, NEEDS_REVIEW, CANCELLED);
            case APPROVED -> EnumSet.of(PICKING, CANCELLED);
            case PICKING -> EnumSet.of(PACKED, NEEDS_REVIEW, CANCELLED);
            case PACKED -> EnumSet.of(READY_TO_SHIP, CANCELLED);
            case READY_TO_SHIP -> EnumSet.of(SHIPPED, CANCELLED);
            case SHIPPED, CANCELLED -> EnumSet.noneOf(SalesOrderStatus.class);
        };
    }

    public boolean canMoveTo(SalesOrderStatus next) {
        return this == next || allowedNext().contains(next);
    }

    public void assertCanMoveTo(SalesOrderStatus next) {
        if (next == null || !canMoveTo(next)) {
            throw new InvalidStateException("Cannot transition sales order from " + this + " to " + next);
        }
    }
}
