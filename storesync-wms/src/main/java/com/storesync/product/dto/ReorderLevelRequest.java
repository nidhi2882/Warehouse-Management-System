package com.storesync.product.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record ReorderLevelRequest(
        @NotNull(message = "Reorder level is required")
        @Min(value = 0, message = "Reorder level must be 0 or greater")
        Integer level
) {
}
