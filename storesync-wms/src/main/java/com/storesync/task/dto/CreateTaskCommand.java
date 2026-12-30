package com.storesync.task.dto;

import com.storesync.task.TaskType;

public record CreateTaskCommand(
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
}
