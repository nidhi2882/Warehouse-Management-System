package com.storesync.order.dto;

import com.storesync.order.Shipment;
import com.storesync.order.ShipmentStatus;

import java.time.OffsetDateTime;

public record ShipmentResponse(
        Long id,
        Long salesOrderId,
        Long warehouseId,
        ShipmentStatus status,
        String carrierName,
        String trackingNumber,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
    public static ShipmentResponse from(Shipment s) {
        return new ShipmentResponse(
                s.getId(),
                s.getSalesOrderId(),
                s.getWarehouseId(),
                s.getStatus(),
                s.getCarrierName(),
                s.getTrackingNumber(),
                s.getCreatedAt(),
                s.getUpdatedAt()
        );
    }
}
