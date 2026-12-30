package com.storesync.user.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;

public record AssignWarehousesRequest(
        @NotNull(message = "Warehouse IDs are required")
        List<Long> warehouseIds
) {
}
