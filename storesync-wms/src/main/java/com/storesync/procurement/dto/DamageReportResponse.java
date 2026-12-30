package com.storesync.procurement.dto;

import com.storesync.procurement.DamageReport;

import java.time.OffsetDateTime;

public record DamageReportResponse(
        Long id,
        Long grnLineId,
        int quantity,
        String reason,
        String description,
        String photoUrl,
        Long reportedBy,
        OffsetDateTime createdAt
) {
    public static DamageReportResponse from(DamageReport d) {
        return new DamageReportResponse(
                d.getId(),
                d.getGrnLineId(),
                d.getQuantity(),
                d.getReason(),
                d.getDescription(),
                d.getPhotoUrl(),
                d.getReportedBy(),
                d.getCreatedAt()
        );
    }
}
