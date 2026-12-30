package com.storesync.task;

import com.storesync.common.api.PagedResponse;
import com.storesync.task.dto.CreateTaskCommand;
import com.storesync.task.dto.TaskResponse;

public interface TaskService {

    TaskResponse createTask(CreateTaskCommand command);

    PagedResponse<TaskResponse> list(
            Long warehouseId,
            TaskStatus status,
            TaskType taskType,
            Long workerId,
            Integer page,
            Integer size,
            Long actorUserId
    );

    PagedResponse<TaskResponse> listMyTasks(
            TaskStatus status,
            Integer page,
            Integer size,
            Long workerUserId
    );

    TaskResponse getById(Long taskId, Long actorUserId);

    // ---- Hand-written state-transition methods (TODO: implement before wiring POST/PATCH routes) ----

    TaskResponse assign(Long taskId, Long workerId, Long actorUserId);

    TaskResponse start(Long taskId, Long actorUserId);

    TaskResponse complete(Long taskId, Long targetLocationId, Long actorUserId);

    TaskResponse shortComplete(Long taskId, int completedQty, String notes, Long actorUserId);

    TaskResponse cancel(Long taskId, String reason, Long actorUserId);
}
