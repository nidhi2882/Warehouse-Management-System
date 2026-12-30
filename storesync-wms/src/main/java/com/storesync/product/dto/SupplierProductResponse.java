package com.storesync.product.dto;

import java.math.BigDecimal;

public record SupplierProductResponse(
        Long supplierId,
        Long productId,
        String productSku,
        String productName,
        BigDecimal supplierPrice
) {
}
