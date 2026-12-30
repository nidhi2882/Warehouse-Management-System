package com.storesync.procurement;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;

@Entity
@Table(name = "grn")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Grn {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "grn_number", nullable = false, unique = true, length = 30)
    private String grnNumber;

    @Column(name = "po_id", nullable = false)
    private Long poId;

    @Column(name = "warehouse_id", nullable = false)
    private Long warehouseId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private GrnStatus status = GrnStatus.DRAFT;

    @Column(name = "received_by")
    private Long receivedBy;

    @Column(name = "received_at")
    private OffsetDateTime receivedAt;

    @Column(length = 255)
    private String remarks;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    public Grn(String grnNumber, Long poId, Long warehouseId, Long receivedBy, String remarks) {
        this.grnNumber = grnNumber;
        this.poId = poId;
        this.warehouseId = warehouseId;
        this.status = GrnStatus.DRAFT;
        this.receivedBy = receivedBy;
        this.remarks = remarks;
    }

    @PrePersist
    void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = OffsetDateTime.now();
        }
    }
}
