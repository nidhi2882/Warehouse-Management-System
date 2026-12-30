package com.storesync.procurement.dto;

import com.storesync.procurement.Grn;
import com.storesync.procurement.GrnStatus;
import com.storesync.procurement.PoItem;
import com.storesync.procurement.PurchaseOrder;
import com.storesync.procurement.PurchaseOrderStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public record PurchaseOrderResponse(
        Long id,
        String poNumber,
        Long supplierId,
        Long warehouseId,
        PurchaseOrderStatus status,
        LocalDate expectedDate,
        Long createdBy,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        List<PoItemResponse> items,
        List<GrnSummary> grns
) {
    public record PoItemResponse(
            Long id,
            Long productId,
            int orderedQty,
            int receivedQty,
            BigDecimal unitCost
    ) {
        public static PoItemResponse from(PoItem item) {
            return new PoItemResponse(
                    item.getId(),
                    item.getProductId(),
                    item.getOrderedQty(),
                    item.getReceivedQty(),
                    item.getUnitCost()
            );
        }
    }

    public record GrnSummary(
            Long id,
            String grnNumber,
            GrnStatus status,
            OffsetDateTime receivedAt,
            OffsetDateTime createdAt
    ) {
        public static GrnSummary from(Grn g) {
            return new GrnSummary(g.getId(), g.getGrnNumber(), g.getStatus(), g.getReceivedAt(), g.getCreatedAt());
        }
    }

    public static PurchaseOrderResponse from(PurchaseOrder po, List<PoItem> items, List<Grn> grns) {
        return new PurchaseOrderResponse(
                po.getId(),
                po.getPoNumber(),
                po.getSupplierId(),
                po.getWarehouseId(),
                po.getStatus(),
                po.getExpectedDate(),
                po.getCreatedBy(),
                po.getCreatedAt(),
                po.getUpdatedAt(),
                items.stream().map(PoItemResponse::from).toList(),
                grns.stream().map(GrnSummary::from).toList()
        );
    }
}
