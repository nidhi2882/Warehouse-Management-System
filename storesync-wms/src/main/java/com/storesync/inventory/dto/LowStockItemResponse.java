package com.storesync.inventory.dto;

public record LowStockItemResponse(
        Long productId,
        String productSku,
        String productName,
        Long warehouseId,
        int available,
        int reorderLevel,
        int deficit
) {
}
