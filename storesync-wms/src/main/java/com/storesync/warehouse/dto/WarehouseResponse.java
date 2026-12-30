package com.storesync.warehouse.dto;

import com.storesync.warehouse.Warehouse;

import java.time.OffsetDateTime;

public record WarehouseResponse(
        Long id,
        String code,
        String name,
        String address,
        String city,
        String state,
        boolean active,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
    public static WarehouseResponse from(Warehouse warehouse) {
        return new WarehouseResponse(
                warehouse.getId(),
                warehouse.getCode(),
                warehouse.getName(),
                warehouse.getAddress(),
                warehouse.getCity(),
                warehouse.getState(),
                warehouse.isActive(),
                warehouse.getCreatedAt(),
                warehouse.getUpdatedAt()
        );
    }
}
