package com.storesync.procurement.dto;

import com.storesync.procurement.DamageReport;
import com.storesync.procurement.Grn;
import com.storesync.procurement.GrnLine;
import com.storesync.procurement.GrnStatus;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

public record GrnResponse(
        Long id,
        String grnNumber,
        Long poId,
        Long warehouseId,
        GrnStatus status,
        Long receivedBy,
        OffsetDateTime receivedAt,
        String remarks,
        OffsetDateTime createdAt,
        List<GrnLineResponse> lines
) {
    public record GrnLineResponse(
            Long id,
            Long poItemId,
            Long productId,
            int receivedQty,
            int acceptedQty,
            int damagedQty,
            List<DamageReportResponse> damageReports
    ) {
        public static GrnLineResponse from(GrnLine line, List<DamageReport> reports) {
            return new GrnLineResponse(
                    line.getId(),
                    line.getPoItemId(),
                    line.getProductId(),
                    line.getReceivedQty(),
                    line.getAcceptedQty(),
                    line.getDamagedQty(),
                    reports.stream().map(DamageReportResponse::from).toList()
            );
        }
    }

    public static GrnResponse from(Grn grn, List<GrnLine> lines, Map<Long, List<DamageReport>> reportsByLineId) {
        return new GrnResponse(
                grn.getId(),
                grn.getGrnNumber(),
                grn.getPoId(),
                grn.getWarehouseId(),
                grn.getStatus(),
                grn.getReceivedBy(),
                grn.getReceivedAt(),
                grn.getRemarks(),
                grn.getCreatedAt(),
                lines.stream()
                        .map(l -> GrnLineResponse.from(l, reportsByLineId.getOrDefault(l.getId(), List.of())))
                        .toList()
        );
    }
}
