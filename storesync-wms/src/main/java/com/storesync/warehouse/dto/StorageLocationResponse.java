package com.storesync.warehouse.dto;

import com.storesync.warehouse.LocationType;
import com.storesync.warehouse.StorageLocation;

public record StorageLocationResponse(
        Long id,
        Long warehouseId,
        String code,
        LocationType type,
        String zone,
        String rowNo,
        String shelf,
        String bin,
        boolean active
) {
    public static StorageLocationResponse from(StorageLocation location) {
        return new StorageLocationResponse(
                location.getId(),
                location.getWarehouseId(),
                location.getCode(),
                location.getType(),
                location.getZone(),
                location.getRowNo(),
                location.getShelf(),
                location.getBin(),
                location.isActive()
        );
    }
}
