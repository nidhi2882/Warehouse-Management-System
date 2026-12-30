package com.storesync.product.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

public record ReplaceSupplierProductsRequest(
        @NotNull(message = "Items list is required")
        @Valid
        List<SupplierProductItem> items
) {
    public record SupplierProductItem(
            @NotNull(message = "Product ID is required")
            Long productId,

            @DecimalMin(value = "0.00", message = "Supplier price cannot be negative")
            BigDecimal supplierPrice
    ) {
    }
}
