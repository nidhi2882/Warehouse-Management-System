package com.storesync.inventory.dto;

import com.storesync.inventory.MovementType;

import java.time.OffsetDateTime;

public record StockMovementResponse(
        Long id,
        Long productId,
        Long warehouseId,
        Long fromLocationId,
        String fromLocationCode,
        Long toLocationId,
        String toLocationCode,
        int quantity,
        MovementType movementType,
        String reason,
        String referenceType,
        Long referenceId,
        Long performedBy,
        OffsetDateTime createdAt
) {
}
