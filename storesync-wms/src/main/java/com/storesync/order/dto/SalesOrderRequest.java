package com.storesync.order.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public record SalesOrderRequest(
        @NotNull(message = "Customer ID is required")
        Long customerId,

        @NotNull(message = "Origin warehouse ID is required")
        Long originWarehouseId,

        @Size(max = 255, message = "Shipping address must be at most 255 characters")
        String shippingAddress,

        @NotEmpty(message = "At least one order item is required")
        @Valid
        List<SalesOrderItemRequest> items
) {
    public record SalesOrderItemRequest(
            @NotNull(message = "Product ID is required")
            Long productId,

            @NotNull(message = "Quantity is required")
            @Positive(message = "Quantity must be greater than 0")
            Integer quantity,

            @DecimalMin(value = "0.00", message = "Unit price cannot be negative")
            BigDecimal unitPrice
    ) {
    }
}
