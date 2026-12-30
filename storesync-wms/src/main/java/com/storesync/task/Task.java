package com.storesync.task;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;

@Entity
@Table(name = "tasks")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Task {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "task_type", nullable = false, length = 20)
    private TaskType taskType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TaskStatus status = TaskStatus.ASSIGNED;

    @Column(name = "warehouse_id", nullable = false)
    private Long warehouseId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "completed_qty", nullable = false)
    private int completedQty = 0;

    @Column(name = "from_location_id")
    private Long fromLocationId;

    @Column(name = "to_location_id")
    private Long toLocationId;

    @Column(name = "assigned_worker_id")
    private Long assignedWorkerId;

    @Column(name = "assigned_by")
    private Long assignedBy;

    @Column(name = "reference_type", length = 30)
    private String referenceType;

    @Column(name = "reference_id")
    private Long referenceId;

    // Phase 2 columns (mapped for Hibernate validate, unused in Phase 1)
    @Column(nullable = false, length = 10)
    private String priority = "NORMAL";

    @Column(name = "due_at")
    private OffsetDateTime dueAt;

    @Column(name = "sequence_no")
    private Integer sequenceNo;

    @Column(name = "parent_task_id")
    private Long parentTaskId;

    @Column(length = 255)
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Column(name = "completed_at")
    private OffsetDateTime completedAt;

    public Task(
            TaskType taskType,
            Long warehouseId,
            Long productId,
            int quantity,
            Long fromLocationId,
            Long toLocationId,
            Long assignedWorkerId,
            Long assignedBy,
            String referenceType,
            Long referenceId,
            String notes
    ) {
        this.taskType = taskType;
        this.status = TaskStatus.ASSIGNED;
        this.warehouseId = warehouseId;
        this.productId = productId;
        this.quantity = quantity;
        this.completedQty = 0;
        this.fromLocationId = fromLocationId;
        this.toLocationId = toLocationId;
        this.assignedWorkerId = assignedWorkerId;
        this.assignedBy = assignedBy;
        this.referenceType = referenceType;
        this.referenceId = referenceId;
        this.priority = "NORMAL";
        this.notes = notes;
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
