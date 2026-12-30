package com.storesync.product;

import com.storesync.product.dto.ReorderLevelResponse;

import java.util.List;

public interface ReorderLevelService {

    List<ReorderLevelResponse> listByWarehouse(Long warehouseId, Long actorUserId);

    ReorderLevelResponse upsert(Long warehouseId, Long productId, int level, Long actorUserId);
}
