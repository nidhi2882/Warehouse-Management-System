package com.storesync.task;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TaskRepository extends JpaRepository<Task, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Task t WHERE t.id = :id")
    Optional<Task> findForUpdateById(@Param("id") Long id);

    @Query("""
            SELECT t FROM Task t
            WHERE t.assignedWorkerId = :workerId
              AND (:status IS NULL OR t.status = :status)
            ORDER BY t.createdAt DESC, t.id DESC
            """)
    Page<Task> findByWorker(
            @Param("workerId") Long workerId,
            @Param("status") TaskStatus status,
            Pageable pageable
    );

    @Query("""
            SELECT t FROM Task t
            WHERE (:warehouseIds IS NULL OR t.warehouseId IN :warehouseIds)
              AND (:warehouseId IS NULL OR t.warehouseId = :warehouseId)
              AND (:status IS NULL OR t.status = :status)
              AND (:taskType IS NULL OR t.taskType = :taskType)
              AND (:workerId IS NULL OR t.assignedWorkerId = :workerId)
            ORDER BY t.createdAt DESC, t.id DESC
            """)
    Page<Task> search(
            @Param("warehouseIds") Collection<Long> warehouseIds,
            @Param("warehouseId") Long warehouseId,
            @Param("status") TaskStatus status,
            @Param("taskType") TaskType taskType,
            @Param("workerId") Long workerId,
            Pageable pageable
    );

    List<Task> findByReferenceTypeAndReferenceId(String referenceType, Long referenceId);

    List<Task> findByReferenceTypeAndReferenceIdIn(String referenceType, Collection<Long> referenceIds);

    long countByWarehouseIdAndStatus(Long warehouseId, TaskStatus status);

    long countByStatus(TaskStatus status);
}
