package com.storesync.order.dto;

import com.storesync.order.OrderAllocation;
import com.storesync.order.OrderAllocationStatus;
import com.storesync.order.ProposedBy;
import com.storesync.order.SalesOrder;
import com.storesync.order.SalesOrderItem;
import com.storesync.order.SalesOrderItemStatus;
import com.storesync.order.SalesOrderStatus;
import com.storesync.order.Shipment;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

public record SalesOrderResponse(
        Long id,
        String orderNumber,
        Long customerId,
        Long originWarehouseId,
        SalesOrderStatus status,
        BigDecimal totalAmount,
        String shippingAddress,
        Long createdBy,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        List<SalesOrderItemResponse> items,
        List<ShipmentResponse> shipments
) {
    public record AllocationResponse(
            Long id,
            Long orderItemId,
            Long warehouseId,
            int allocatedQty,
            OrderAllocationStatus status,
            ProposedBy proposedBy,
            Long approvedBy,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt
    ) {
        public static AllocationResponse from(OrderAllocation a) {
            return new AllocationResponse(
                    a.getId(),
                    a.getOrderItemId(),
                    a.getWarehouseId(),
                    a.getAllocatedQty(),
                    a.getStatus(),
                    a.getProposedBy(),
                    a.getApprovedBy(),
                    a.getCreatedAt(),
                    a.getUpdatedAt()
            );
        }
    }

    public record SalesOrderItemResponse(
            Long id,
            Long productId,
            int quantity,
            BigDecimal unitPrice,
            BigDecimal lineAmount,
            int pickedQty,
            SalesOrderItemStatus status,
            List<AllocationResponse> allocations
    ) {
        public static SalesOrderItemResponse from(SalesOrderItem item, List<OrderAllocation> allocations) {
            return new SalesOrderItemResponse(
                    item.getId(),
                    item.getProductId(),
                    item.getQuantity(),
                    item.getUnitPrice(),
                    item.getLineAmount(),
                    item.getPickedQty(),
                    item.getStatus(),
                    allocations.stream().map(AllocationResponse::from).toList()
            );
        }
    }

    public static SalesOrderResponse from(
            SalesOrder order,
            List<SalesOrderItem> items,
            Map<Long, List<OrderAllocation>> allocationsByItemId,
            List<Shipment> shipments
    ) {
        return new SalesOrderResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getCustomerId(),
                order.getOriginWarehouseId(),
                order.getStatus(),
                order.getTotalAmount(),
                order.getShippingAddress(),
                order.getCreatedBy(),
                order.getCreatedAt(),
                order.getUpdatedAt(),
                items.stream()
                        .map(i -> SalesOrderItemResponse.from(i, allocationsByItemId.getOrDefault(i.getId(), List.of())))
                        .toList(),
                shipments.stream().map(ShipmentResponse::from).toList()
        );
    }
}
