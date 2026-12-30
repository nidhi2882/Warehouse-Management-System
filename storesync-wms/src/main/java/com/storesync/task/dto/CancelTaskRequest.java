package com.storesync.task.dto;

import jakarta.validation.constraints.Size;

public record CancelTaskRequest(
        @Size(max = 255, message = "Reason must be at most 255 characters")
        String reason
) {
}
