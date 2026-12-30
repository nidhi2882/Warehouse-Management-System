package com.storesync.order;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;

@Entity
@Table(name = "order_allocations")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OrderAllocation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_item_id", nullable = false)
    private Long orderItemId;

    @Column(name = "warehouse_id", nullable = false)
    private Long warehouseId;

    @Column(name = "allocated_qty", nullable = false)
    private int allocatedQty;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private OrderAllocationStatus status = OrderAllocationStatus.PROPOSED;

    @Enumerated(EnumType.STRING)
    @Column(name = "proposed_by", nullable = false, length = 10)
    private ProposedBy proposedBy = ProposedBy.SYSTEM;

    @Column(name = "approved_by")
    private Long approvedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public OrderAllocation(Long orderItemId, Long warehouseId, int allocatedQty, ProposedBy proposedBy) {
        this.orderItemId = orderItemId;
        this.warehouseId = warehouseId;
        this.allocatedQty = allocatedQty;
        this.status = OrderAllocationStatus.PROPOSED;
        this.proposedBy = proposedBy != null ? proposedBy : ProposedBy.SYSTEM;
    }

    @PrePersist
    void onCreate() {
        OffsetDateTime now = OffsetDateTime.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = OffsetDateTime.now();
    }
}
