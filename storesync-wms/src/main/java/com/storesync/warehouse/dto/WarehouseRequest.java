package com.storesync.warehouse.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record WarehouseRequest(
        @NotBlank(message = "Warehouse code is required")
        @Size(max = 20, message = "Warehouse code must be at most 20 characters")
        String code,

        @NotBlank(message = "Warehouse name is required")
        @Size(max = 100, message = "Warehouse name must be at most 100 characters")
        String name,

        @Size(max = 255, message = "Address must be at most 255 characters")
        String address,

        @NotBlank(message = "City is required")
        @Size(max = 80, message = "City must be at most 80 characters")
        String city,

        @NotBlank(message = "State is required")
        @Size(max = 80, message = "State must be at most 80 characters")
        String state
) {
}
