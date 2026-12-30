package com.storesync.order.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.List;

public record OverrideAllocationsRequest(
        @NotEmpty(message = "At least one allocation entry is required")
        @Valid
        List<ItemAllocation> allocations
) {
    public record ItemAllocation(
            @NotNull(message = "Order item ID is required")
            Long orderItemId,

            @NotNull(message = "Warehouse ID is required")
            Long warehouseId,

            @NotNull(message = "Allocated quantity is required")
            @Positive(message = "Allocated quantity must be greater than 0")
            Integer allocatedQty
    ) {
    }
}
