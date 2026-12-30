package com.storesync.procurement.dto;

import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record DamageReportRequest(
        @NotNull(message = "Quantity is required")
        @Positive(message = "Quantity must be greater than 0")
        Integer quantity,

        @Size(max = 50, message = "Reason must be at most 50 characters")
        String reason,

        @Size(max = 255, message = "Description must be at most 255 characters")
        String description,

        @Size(max = 255, message = "Photo URL must be at most 255 characters")
        String photoUrl
) {
}
