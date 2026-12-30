package com.storesync.procurement.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record PurchaseOrderRequest(
        @NotNull(message = "Supplier ID is required")
        Long supplierId,

        @NotNull(message = "Warehouse ID is required")
        Long warehouseId,

        LocalDate expectedDate,

        @NotEmpty(message = "At least one PO item is required")
        @Valid
        List<PoItemRequest> items
) {
    public record PoItemRequest(
            @NotNull(message = "Product ID is required")
            Long productId,

            @NotNull(message = "Ordered quantity is required")
            @Positive(message = "Ordered quantity must be greater than 0")
            Integer orderedQty,

            BigDecimal unitCost
    ) {
    }
}
