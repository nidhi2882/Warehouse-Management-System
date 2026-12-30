package com.storesync.task;

import com.storesync.common.api.PagedResponse;
import com.storesync.common.api.PaginationUtils;
import com.storesync.common.audit.AuditService;
import com.storesync.common.exception.BusinessRuleException;
import com.storesync.common.exception.InvalidStateException;
import com.storesync.common.exception.ResourceNotFoundException;
import com.storesync.common.util.TextUtils;
import com.storesync.inventory.InventoryService;
import com.storesync.inventory.MovementType;
import com.storesync.notification.NotificationService;
import com.storesync.task.dto.CreateTaskCommand;
import com.storesync.task.dto.TaskResponse;
import com.storesync.user.Role;
import com.storesync.user.UserAccessService;
import com.storesync.warehouse.LocationType;
import com.storesync.warehouse.StorageLocationService;
import com.storesync.warehouse.WarehouseScopeService;
import com.storesync.warehouse.dto.StorageLocationResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class TaskServiceImpl implements TaskService {

    private final TaskRepository taskRepository;
    private final UserAccessService userAccessService;
    private final WarehouseScopeService warehouseScopeService;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final StorageLocationService locationService;
    private final InventoryService inventoryService;

    @Override
    @Transactional
    public TaskResponse createTask(CreateTaskCommand command) {
        if (command.quantity() <= 0) {
            throw new BusinessRuleException("Task quantity must be greater than 0");
        }
        if (command.assignedWorkerId() != null
                && !userAccessService.isActiveWorkerInWarehouse(command.assignedWorkerId(), command.warehouseId())) {
            throw new BusinessRuleException("Assigned user must be an active WORKER in warehouse " + command.warehouseId());
        }

        Task task = new Task(
                command.taskType(),
                command.warehouseId(),
                command.productId(),
                command.quantity(),
                command.fromLocationId(),
                command.toLocationId(),
                command.assignedWorkerId(),
                command.assignedBy(),
                command.referenceType(),
                command.referenceId(),
                TextUtils.trimToNull(command.notes())
        );
        Task saved = taskRepository.save(task);

        if (saved.getAssignedWorkerId() != null) {
            notificationService.notifyUser(
                    saved.getAssignedWorkerId(),
                    "TASK_ASSIGNED",
                    "New " + saved.getTaskType() + " task #" + saved.getId() + " (qty " + saved.getQuantity() + ")",
                    "TASK",
                    saved.getId()
            );
        }
        log.info("Created task id={}, type={}, warehouseId={}, qty={}, workerId={}",
                saved.getId(), saved.getTaskType(), saved.getWarehouseId(), saved.getQuantity(), saved.getAssignedWorkerId());
        return TaskResponse.from(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<TaskResponse> list(
            Long warehouseId,
            TaskStatus status,
            TaskType taskType,
            Long workerId,
            Integer page,
            Integer size,
            Long actorUserId
    ) {
        Pageable pageable = PaginationUtils.toPageable(page, size);
        boolean isOwner = userAccessService.isOwner(actorUserId);

        if (warehouseId != null) {
            warehouseScopeService.assertAccess(actorUserId, warehouseId);
            Page<Task> result = taskRepository.search(null, warehouseId, status, taskType, workerId, pageable);
            return PagedResponse.from(result.map(TaskResponse::from));
        }

        if (isOwner) {
            Page<Task> result = taskRepository.search(null, null, status, taskType, workerId, pageable);
            return PagedResponse.from(result.map(TaskResponse::from));
        }

        Set<Long> allowedWarehouses = userAccessService.getAssignedWarehouseIds(actorUserId);
        if (allowedWarehouses.isEmpty()) {
            return new PagedResponse<>(List.of(), pageable.getPageNumber(), pageable.getPageSize(), 0, 0);
        }
        Page<Task> result = taskRepository.search(allowedWarehouses, null, status, taskType, workerId, pageable);
        return PagedResponse.from(result.map(TaskResponse::from));
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<TaskResponse> listMyTasks(
            TaskStatus status,
            Integer page,
            Integer size,
            Long workerUserId
    ) {
        Pageable pageable = PaginationUtils.toPageable(page, size);
        Page<Task> result = taskRepository.findByWorker(workerUserId, status, pageable);
        return PagedResponse.from(result.map(TaskResponse::from));
    }

    @Override
    @Transactional(readOnly = true)
    public TaskResponse getById(Long taskId, Long actorUserId) {
        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task", taskId));

        if (!actorUserId.equals(task.getAssignedWorkerId())) {
            warehouseScopeService.assertAccess(actorUserId, task.getWarehouseId());
            if (!userAccessService.isOwner(actorUserId)
                    && userAccessService.isActiveWorkerInWarehouse(actorUserId, task.getWarehouseId())) {
                throw new AccessDeniedException("Workers can only view their own assigned tasks");
            }
        }
        return TaskResponse.from(task);
    }

    // ---- TODO: hand-written task transition methods ----

    @Override
    @Transactional
    public TaskResponse assign(Long taskId, Long workerId, Long actorUserId) {
        Task task = taskRepository.findById(taskId).orElseThrow(() -> new ResourceNotFoundException("Task", taskId));
        warehouseScopeService.assertAccess(actorUserId,task.getWarehouseId());
        if(!userAccessService.isActiveWorkerInWarehouse(workerId,task.getWarehouseId())){
            throw new BusinessRuleException("Assigned user must be an active WORKER in warehouse");
        }
        TaskStatus status = task.getStatus();
        if (status.allowedNext().isEmpty()) {
            throw new InvalidStateException("Cannot assign task in terminal status: " + status);
        }
        Long oldWorkerId = task.getAssignedWorkerId();
        if (workerId.equals(oldWorkerId)) {
            return TaskResponse.from(task);
        }
        if(oldWorkerId!=null){
            notificationService.notifyUser(oldWorkerId,"TASK_UNASSIGNED","Task #" + task.getId() + " is unassigned to you","TASK",task.getId());
        }
        task.setAssignedWorkerId(workerId);
        task.setAssignedBy(actorUserId);
        Task saved = taskRepository.save(task);
        notificationService.notifyUser(workerId, "TASK_ASSIGNED", "Task #" + saved.getId() + " is assigned to you", "TASK", saved.getId());
        String action = (oldWorkerId != null) ? "REASSIGN_TASK" : "ASSIGN_TASK";
        String details = (oldWorkerId != null)
                ? "Reassigned workerId: " + oldWorkerId + " -> " + workerId
                : "Assigned workerId=" + workerId;
        auditService.log(actorUserId, action, "TASK", saved.getId(), saved.getWarehouseId(), details);
        return TaskResponse.from(saved);
    }

    @Override
    @Transactional
    public TaskResponse start(Long taskId, Long actorUserId) {
        Task task = taskRepository.findById(taskId).orElseThrow(()->new ResourceNotFoundException("Task",taskId));
        assertCanActOnTask(task,actorUserId,"start");
        if(task.getAssignedWorkerId()==null){
            throw new BusinessRuleException("Assign a worker before starting the task");
        }
        if(task.getStatus()==TaskStatus.IN_PROGRESS){
            throw new BusinessRuleException("IN_PROGRESS tasks cannot be started again");
        }
        task.getStatus().assertCanMoveTo(TaskStatus.IN_PROGRESS);
        task.setStatus(TaskStatus.IN_PROGRESS);
        Task saved = taskRepository.save(task);
        //PICK task left
        auditService.log(
                actorUserId,
                "START_TASK",
                "TASK",
                saved.getId(),
                saved.getWarehouseId(),
                "Started " + saved.getTaskType() + " task (workerId=" + saved.getAssignedWorkerId() + ")"
        );
        return TaskResponse.from(saved);
    }

    @Override
    @Transactional
    public TaskResponse complete(Long taskId, Long targetLocationId, Long actorUserId) {
        //load the task
        Task task = taskRepository.findById(taskId).orElseThrow(()->new ResourceNotFoundException("Task",taskId));
        //authenticate the worker
        assertCanActOnTask(task,actorUserId,"complete");
        if (task.getStatus() == TaskStatus.COMPLETED) throw new InvalidStateException("Task is already COMPLETED");
        task.getStatus().assertCanMoveTo(TaskStatus.COMPLETED);
        //putaway task
        if(task.getTaskType()==TaskType.PUTAWAY) {
            Long toLoc = (targetLocationId != null) ? targetLocationId : task.getToLocationId();
            if (toLoc == null) {
                throw new BusinessRuleException("Target STORAGE location is required to complete PUTAWAY");
            }
            StorageLocationResponse destination = locationService.getById(toLoc);
            if (!destination.warehouseId().equals(task.getWarehouseId())) {
                throw new BusinessRuleException("Destination location does not belong to warehouse " + task.getWarehouseId());
            }
            if (destination.type() != LocationType.STORAGE) {
                throw new BusinessRuleException("Destination location must be of type STORAGE");
            }
            if (!destination.active()) {
                throw new BusinessRuleException("Destination location '" + destination.code() + "' is inactive");
            }
            Long fromLoc = (task.getFromLocationId() != null)
                    ? task.getFromLocationId()
                    : locationService.getSystemLocationId(task.getWarehouseId(), LocationType.RECEIVING);
            inventoryService.move(
                    task.getProductId(), task.getWarehouseId(),
                    fromLoc, toLoc, task.getQuantity(),
                    MovementType.PUTAWAY, "TASK", task.getId(), actorUserId
            );
            task.setToLocationId(toLoc);
            task.setFromLocationId(fromLoc);
        }

        //pick left
        task.setStatus(TaskStatus.COMPLETED);
        task.setCompletedQty(task.getQuantity());
        task.setCompletedAt(OffsetDateTime.now());
        Task saved = taskRepository.save(task);
        auditService.log(
                actorUserId,
                "COMPLETE_TASK",
                "TASK",
                saved.getId(),
                saved.getWarehouseId(),
                "Completed " + saved.getTaskType() + " qty=" + saved.getQuantity()
        );
        return TaskResponse.from(saved);
    }


    @Override
    @Transactional
    public TaskResponse shortComplete(Long taskId, int completedQty, String notes, Long actorUserId) {
        //load the task
        Task task = taskRepository.findForUpdateById(taskId).orElseThrow(()->new ResourceNotFoundException("Task",taskId));
        assertCanActOnTask(task, actorUserId, "short-complete");
        if (task.getTaskType() != TaskType.PICK) {
            throw new BusinessRuleException("Short completion is only supported for PICK tasks");
        }
        if (task.getStatus() == TaskStatus.SHORT) {
            throw new InvalidStateException("Task is already marked SHORT");
        }
        task.getStatus().assertCanMoveTo(TaskStatus.SHORT);
        if (completedQty < 0 || completedQty >= task.getQuantity()) {
            throw new BusinessRuleException("completedQty must be >= 0 and less than task quantity");
        }
        int shortQty = task.getQuantity() - completedQty;
        inventoryService.release(task.getProductId(), task.getWarehouseId(), shortQty, "TASK_SHORT_PICK", task.getId(), actorUserId);
        task.setCompletedQty(completedQty);
        task.setStatus(TaskStatus.SHORT);
        task.setCompletedAt(OffsetDateTime.now());
        String trimmedNotes = TextUtils.trimToNull(notes);
        if (trimmedNotes != null) {
            task.setNotes(trimmedNotes);
        }
        Task saved = taskRepository.save(task);
        String msg = "Short pick on task #" + saved.getId()
                + " (picked=" + completedQty + ", short=" + shortQty + ")";
        notificationService.notifyRoleInWarehouse(Role.SALES_MANAGER, saved.getWarehouseId(), "TASK_SHORT", msg, "TASK", saved.getId());
        notificationService.notifyRoleInWarehouse(Role.WAREHOUSE_MANAGER, saved.getWarehouseId(), "TASK_SHORT", msg, "TASK", saved.getId());
        auditService.log(actorUserId, "SHORT_COMPLETE_TASK", "TASK", saved.getId(), saved.getWarehouseId(),
                "completedQty=" + completedQty + ", shortQty=" + shortQty);
        return TaskResponse.from(saved);
    }

    @Override
    @Transactional
    public TaskResponse cancel(Long taskId, String reason, Long actorUserId) {
        //load the task
        Task task = taskRepository.findById(taskId).orElseThrow(()->new ResourceNotFoundException("Task",taskId));
        warehouseScopeService.assertAccess(actorUserId, task.getWarehouseId());
        if (!userAccessService.isOwner(actorUserId)
                && userAccessService.isActiveWorkerInWarehouse(actorUserId, task.getWarehouseId())) {
            throw new AccessDeniedException("Workers cannot cancel tasks");
        }
        if(task.getStatus()==TaskStatus.CANCELLED){
            throw new InvalidStateException("Cancelled Task Cannot be cancelled again");
        }
        task.getStatus().assertCanMoveTo(TaskStatus.CANCELLED);
        task.setStatus(TaskStatus.CANCELLED);
        task.setNotes(TextUtils.trimToNull(reason));
        Task saved = taskRepository.save(task);
        if (saved.getAssignedWorkerId() != null) {
            notificationService.notifyUser(
                    saved.getAssignedWorkerId(),
                    "TASK_CANCELLED",
                    "Task #" + saved.getId() + " was cancelled",
                    "TASK",
                    saved.getId()
            );
        }
        auditService.log(
                actorUserId,
                "CANCEL_TASK",
                "TASK",
                saved.getId(),
                saved.getWarehouseId(),
                "Cancelled " + saved.getTaskType() + " task" + (saved.getNotes() != null ? ": " + saved.getNotes() : "")
        );
        return TaskResponse.from(saved);
    }

    private void assertCanActOnTask(Task task, Long actorUserId, String action) {
        if (!actorUserId.equals(task.getAssignedWorkerId())) {
            warehouseScopeService.assertAccess(actorUserId, task.getWarehouseId());
            if (!userAccessService.isOwner(actorUserId)
                    && userAccessService.isActiveWorkerInWarehouse(actorUserId, task.getWarehouseId())) {
                throw new AccessDeniedException("Only the assigned worker or a manager can " + action + " this task");
            }
        }
    }
}