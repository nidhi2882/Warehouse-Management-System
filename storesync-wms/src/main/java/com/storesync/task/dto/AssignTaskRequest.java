package com.storesync.task.dto;

import jakarta.validation.constraints.NotNull;

public record AssignTaskRequest(
        @NotNull(message = "Worker ID is required")
        Long workerId
) {
}
