package com.storesync.product.dto;

public record ReorderLevelResponse(
        Long productId,
        String productSku,
        String productName,
        Long warehouseId,
        int level
) {
}
