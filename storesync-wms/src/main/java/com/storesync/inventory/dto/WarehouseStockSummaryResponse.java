package com.storesync.inventory.dto;

public record WarehouseStockSummaryResponse(
        Long warehouseId,
        String warehouseCode,
        String warehouseName,
        Long productId,
        String productSku,
        String productName,
        int onHand,
        int reserved,
        int available,
        int receivingQty
) {
}
