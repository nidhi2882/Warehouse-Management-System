package com.storesync.task.dto;

import com.storesync.task.Task;
import com.storesync.task.TaskStatus;
import com.storesync.task.TaskType;

import java.time.OffsetDateTime;

public record TaskResponse(
        Long id,
        TaskType taskType,
        TaskStatus status,
        Long warehouseId,
        Long productId,
        int quantity,
        int completedQty,
        Long fromLocationId,
        Long toLocationId,
        Long assignedWorkerId,
        Long assignedBy,
        String referenceType,
        Long referenceId,
        String notes,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        OffsetDateTime completedAt
) {
    public static TaskResponse from(Task t) {
        return new TaskResponse(
                t.getId(),
                t.getTaskType(),
                t.getStatus(),
                t.getWarehouseId(),
                t.getProductId(),
                t.getQuantity(),
                t.getCompletedQty(),
                t.getFromLocationId(),
                t.getToLocationId(),
                t.getAssignedWorkerId(),
                t.getAssignedBy(),
                t.getReferenceType(),
                t.getReferenceId(),
                t.getNotes(),
                t.getCreatedAt(),
                t.getUpdatedAt(),
                t.getCompletedAt()
        );
    }
}
