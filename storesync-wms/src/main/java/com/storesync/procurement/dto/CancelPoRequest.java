package com.storesync.procurement.dto;

import jakarta.validation.constraints.Size;

public record CancelPoRequest(
        @Size(max = 255, message = "Reason must be at most 255 characters")
        String reason
) {
}
