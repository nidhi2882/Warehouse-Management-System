package com.storesync.warehouse.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record StorageLocationRequest(
        @NotBlank(message = "Location code is required")
        @Size(max = 30, message = "Location code must be at most 30 characters")
        String code,

        @Size(max = 20, message = "Zone must be at most 20 characters")
        String zone,

        @Size(max = 20, message = "Row must be at most 20 characters")
        String rowNo,

        @Size(max = 20, message = "Shelf must be at most 20 characters")
        String shelf,

        @Size(max = 20, message = "Bin must be at most 20 characters")
        String bin
) {
}
