package com.storesync.task;

import com.storesync.common.api.ApiResponse;
import com.storesync.common.api.PagedResponse;
import com.storesync.common.security.UserPrincipal;
import com.storesync.task.dto.AssignTaskRequest;
import com.storesync.task.dto.CancelTaskRequest;
import com.storesync.task.dto.CompleteTaskRequest;
import com.storesync.task.dto.ShortTaskRequest;
import com.storesync.task.dto.TaskResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/tasks")
@RequiredArgsConstructor
public class TaskController {

    private final TaskService taskService;

    @GetMapping
    @PreAuthorize("hasAnyRole('OWNER','WAREHOUSE_MANAGER','SALES_MANAGER')")
    public ApiResponse<PagedResponse<TaskResponse>> list(
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(required = false) TaskType taskType,
            @RequestParam(required = false) Long workerId,
            @RequestParam(defaultValue = "0") Integer page,
            @RequestParam(defaultValue = "20") Integer size,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok(taskService.list(warehouseId, status, taskType, workerId, page, size, principal.getId()));
    }

    @GetMapping("/my")
    @PreAuthorize("hasRole('WORKER')")
    public ApiResponse<PagedResponse<TaskResponse>> listMyTasks(
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(defaultValue = "0") Integer page,
            @RequestParam(defaultValue = "20") Integer size,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok(taskService.listMyTasks(status, page, size, principal.getId()));
    }

    @GetMapping("/{id}")
    public ApiResponse<TaskResponse> getById(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok(taskService.getById(id, principal.getId()));
    }

    @PatchMapping("/{id}/assign")
    @PreAuthorize("hasAnyRole('OWNER','WAREHOUSE_MANAGER','SALES_MANAGER')")
    public ApiResponse<TaskResponse> assign(
            @PathVariable Long id,
            @Valid @RequestBody AssignTaskRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("Task assigned",
                taskService.assign(id, request.workerId(), principal.getId()));
    }

    @PostMapping("/{id}/start")
    public ApiResponse<TaskResponse> start(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("Task started", taskService.start(id, principal.getId()));
    }

    @PostMapping("/{id}/complete")
    public ApiResponse<TaskResponse> complete(
            @PathVariable Long id,
            @RequestBody(required = false) CompleteTaskRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        Long targetLocationId = (request != null) ? request.targetLocationId() : null;
        return ApiResponse.ok("Task completed",
                taskService.complete(id, targetLocationId, principal.getId()));
    }

    @PostMapping("/{id}/short")
    public ApiResponse<TaskResponse> shortComplete(
            @PathVariable Long id,
            @Valid @RequestBody ShortTaskRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("Task marked short",
                taskService.shortComplete(id, request.completedQty(), request.notes(), principal.getId()));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('OWNER','WAREHOUSE_MANAGER','SALES_MANAGER')")
    public ApiResponse<TaskResponse> cancel(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) CancelTaskRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        String reason = (request != null) ? request.reason() : null;
        return ApiResponse.ok("Task cancelled", taskService.cancel(id, reason, principal.getId()));
    }
}
