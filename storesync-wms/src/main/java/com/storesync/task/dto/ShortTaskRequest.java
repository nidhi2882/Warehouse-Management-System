package com.storesync.task.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ShortTaskRequest(
        @NotNull(message = "Completed quantity is required")
        @Min(value = 0, message = "Completed quantity cannot be negative")
        Integer completedQty,

        @Size(max = 255, message = "Notes must be at most 255 characters")
        String notes
) {
}
