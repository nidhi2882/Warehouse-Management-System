package com.storesync.inventory;

public interface InventoryStockCheckService {

    boolean hasStockAtLocation(Long locationId);

    boolean hasStockInWarehouse(Long warehouseId);
}
