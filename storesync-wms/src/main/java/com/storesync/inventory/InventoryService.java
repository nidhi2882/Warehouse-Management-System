package com.storesync.inventory;

import com.storesync.common.api.PagedResponse;
import com.storesync.inventory.dto.LowStockItemResponse;
import com.storesync.inventory.dto.StockAdjustmentRequest;
import com.storesync.inventory.dto.StockItemResponse;
import com.storesync.inventory.dto.StockMovementResponse;
import com.storesync.inventory.dto.WarehouseStockSummaryResponse;

public interface InventoryService {

    void receive(
            Long productId,
            Long warehouseId,
            Long locationId,
            int quantity,
            String referenceType,
            Long referenceId,
            Long actorUserId
    );

    void move(
            Long productId,
            Long warehouseId,
            Long fromLocationId,
            Long toLocationId,
            int quantity,
            MovementType movementType,
            String referenceType,
            Long referenceId,
            Long actorUserId
    );

    void reserve(
            Long productId,
            Long warehouseId,
            int quantity,
            String referenceType,
            Long referenceId,
            Long actorUserId
    );

    void release(
            Long productId,
            Long warehouseId,
            int quantity,
            String referenceType,
            Long referenceId,
            Long actorUserId
    );

    void deduct(
            Long productId,
            Long warehouseId,
            int quantity,
            String referenceType,
            Long referenceId,
            Long actorUserId
    );

    StockItemResponse adjust(Long warehouseId, StockAdjustmentRequest request, Long actorUserId);

    PagedResponse<StockItemResponse> getWarehouseStock(
            Long warehouseId,
            Long productId,
            Long locationId,
            Integer page,
            Integer size,
            Long actorUserId
    );

    PagedResponse<WarehouseStockSummaryResponse> getStockSummary(Long productId, Integer page, Integer size);

    PagedResponse<LowStockItemResponse> getLowStock(
            Long warehouseId,
            Integer page,
            Integer size,
            Long actorUserId
    );

    PagedResponse<StockMovementResponse> getProductMovements(
            Long productId,
            Long warehouseId,
            Integer page,
            Integer size,
            Long actorUserId
    );

    int getAvailableStock(Long productId, Long warehouseId);
}
