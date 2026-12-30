package com.storesync.inventory.dto;

import com.storesync.inventory.AdjustmentReason;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record StockAdjustmentRequest(
        @NotNull(message = "Product ID is required")
        Long productId,

        @NotNull(message = "Location ID is required")
        Long locationId,

        @NotNull(message = "Quantity is required")
        Integer quantity,

        @NotNull(message = "Reason is required")
        AdjustmentReason reason,

        @Size(max = 200, message = "Note must be at most 200 characters")
        String note
) {
}
