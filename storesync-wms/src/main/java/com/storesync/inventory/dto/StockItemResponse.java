package com.storesync.inventory.dto;

import com.storesync.warehouse.LocationType;

import java.time.OffsetDateTime;

public record StockItemResponse(
        Long inventoryId,
        Long warehouseId,
        Long locationId,
        String locationCode,
        LocationType locationType,
        Long productId,
        String productSku,
        String productName,
        int onHand,
        int reserved,
        int available,
        OffsetDateTime updatedAt
) {
}
