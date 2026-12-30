package com.storesync.procurement;

import com.storesync.common.exception.InvalidStateException;

import java.util.EnumSet;
import java.util.Set;

public enum GrnStatus {
    DRAFT,
    CONFIRMED,
    CANCELLED;

    public Set<GrnStatus> allowedNext() {
        return switch (this) {
            case DRAFT -> EnumSet.of(CONFIRMED, CANCELLED);
            case CONFIRMED, CANCELLED -> EnumSet.noneOf(GrnStatus.class);
        };
    }

    public boolean canMoveTo(GrnStatus next) {
        return this == next || allowedNext().contains(next);
    }

    public void assertCanMoveTo(GrnStatus next) {
        if (next == null || !canMoveTo(next)) {
            throw new InvalidStateException("Cannot transition GRN from " + this + " to " + next);
        }
    }
}
