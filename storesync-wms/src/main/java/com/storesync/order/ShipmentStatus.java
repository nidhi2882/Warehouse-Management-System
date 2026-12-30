package com.storesync.order;

import com.storesync.common.exception.InvalidStateException;

import java.util.EnumSet;
import java.util.Set;

public enum ShipmentStatus {
    READY_TO_SHIP,
    HANDED_OVER,
    CANCELLED;

    public Set<ShipmentStatus> allowedNext() {
        return switch (this) {
            case READY_TO_SHIP -> EnumSet.of(HANDED_OVER, CANCELLED);
            case HANDED_OVER, CANCELLED -> EnumSet.noneOf(ShipmentStatus.class);
        };
    }

    public boolean canMoveTo(ShipmentStatus next) {
        return this == next || allowedNext().contains(next);
    }

    public void assertCanMoveTo(ShipmentStatus next) {
        if (next == null || !canMoveTo(next)) {
            throw new InvalidStateException("Cannot transition shipment from " + this + " to " + next);
        }
    }
}
