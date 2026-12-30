package com.storesync.warehouse;

public interface WarehouseScopeService {

    /**
     * Ensures the given user is allowed to access the specified warehouse.
     * OWNER bypasses warehouse-level checks; other roles must be assigned to the warehouse.
     */
    void assertAccess(Long userId, Long warehouseId);
}
