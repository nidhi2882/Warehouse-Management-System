package com.storesync.task;

import com.storesync.common.exception.InvalidStateException;

import java.util.EnumSet;
import java.util.Set;

public enum TaskStatus {
    ASSIGNED,
    IN_PROGRESS,
    COMPLETED,
    SHORT,
    CANCELLED;

    public Set<TaskStatus> allowedNext() {
        return switch (this) {
            case ASSIGNED -> EnumSet.of(IN_PROGRESS, CANCELLED);
            case IN_PROGRESS -> EnumSet.of(COMPLETED, SHORT, CANCELLED);
            case COMPLETED, SHORT, CANCELLED -> EnumSet.noneOf(TaskStatus.class);
        };
    }

    public boolean canMoveTo(TaskStatus next) {
        return this == next || allowedNext().contains(next);
    }

    public void assertCanMoveTo(TaskStatus next) {
        if (next == null || !canMoveTo(next)) {
            throw new InvalidStateException("Cannot transition task from " + this + " to " + next);
        }
    }
}
