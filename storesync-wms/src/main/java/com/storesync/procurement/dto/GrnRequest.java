package com.storesync.procurement.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record GrnRequest(
        @Size(max = 255, message = "Remarks must be at most 255 characters")
        String remarks,

        @NotEmpty(message = "At least one GRN line is required")
        @Valid
        List<GrnLineRequest> lines
) {
    public record GrnLineRequest(
            @NotNull(message = "PO item ID is required")
            Long poItemId,

            @NotNull(message = "Received quantity is required")
            @Min(value = 0, message = "Received quantity cannot be negative")
            Integer receivedQty,

            @NotNull(message = "Accepted quantity is required")
            @Min(value = 0, message = "Accepted quantity cannot be negative")
            Integer acceptedQty,

            @NotNull(message = "Damaged quantity is required")
            @Min(value = 0, message = "Damaged quantity cannot be negative")
            Integer damagedQty
    ) {
    }
}
