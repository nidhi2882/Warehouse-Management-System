package com.storesync.product.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record ProductRequest(
        @NotBlank(message = "SKU is required")
        @Size(max = 50, message = "SKU must be at most 50 characters")
        String sku,

        @NotBlank(message = "Product name is required")
        @Size(max = 150, message = "Product name must be at most 150 characters")
        String name,

        @Size(max = 80, message = "Category must be at most 80 characters")
        String category,

        @Size(max = 20, message = "UOM must be at most 20 characters")
        String uom,

        @DecimalMin(value = "0.00", message = "Unit price cannot be negative")
        BigDecimal unitPrice,

        @DecimalMin(value = "0.00", message = "Cost price cannot be negative")
        BigDecimal costPrice
) {
}
