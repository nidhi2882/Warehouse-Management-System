package com.storesync.order;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Optional;

public interface SalesOrderRepository extends JpaRepository<SalesOrder, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM SalesOrder o WHERE o.id = :id")
    Optional<SalesOrder> findForUpdateById(@Param("id") Long id);

    @Query("""
            SELECT o FROM SalesOrder o
            WHERE (:status IS NULL OR o.status = :status)
              AND (:customerId IS NULL OR o.customerId = :customerId)
              AND (:originWarehouseId IS NULL OR o.originWarehouseId = :originWarehouseId)
            ORDER BY o.createdAt DESC, o.id DESC
            """)
    Page<SalesOrder> searchAll(
            @Param("status") SalesOrderStatus status,
            @Param("customerId") Long customerId,
            @Param("originWarehouseId") Long originWarehouseId,
            Pageable pageable
    );

    // Visibility rule: user has access if assigned warehouse is origin OR any fulfilling warehouse.
    @Query("""
            SELECT DISTINCT o FROM SalesOrder o
            WHERE (:status IS NULL OR o.status = :status)
              AND (:customerId IS NULL OR o.customerId = :customerId)
              AND (:originWarehouseId IS NULL OR o.originWarehouseId = :originWarehouseId)
              AND (
                    o.originWarehouseId IN :allowedWarehouseIds
                    OR EXISTS (
                        SELECT 1 FROM SalesOrderItem i
                        JOIN OrderAllocation a ON a.orderItemId = i.id
                        WHERE i.orderId = o.id
                          AND a.warehouseId IN :allowedWarehouseIds
                    )
                  )
            ORDER BY o.createdAt DESC, o.id DESC
            """)
    Page<SalesOrder> searchVisible(
            @Param("allowedWarehouseIds") Collection<Long> allowedWarehouseIds,
            @Param("status") SalesOrderStatus status,
            @Param("customerId") Long customerId,
            @Param("originWarehouseId") Long originWarehouseId,
            Pageable pageable
    );

    long countByStatus(SalesOrderStatus status);

    long countByOriginWarehouseIdAndStatus(Long originWarehouseId, SalesOrderStatus status);
}
