package com.storesync.procurement;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Optional;

public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PurchaseOrder p WHERE p.id = :id")
    Optional<PurchaseOrder> findForUpdateById(@Param("id") Long id);

    @Query("""
            SELECT p FROM PurchaseOrder p
            WHERE (:warehouseIds IS NULL OR p.warehouseId IN :warehouseIds)
              AND (:warehouseId IS NULL OR p.warehouseId = :warehouseId)
              AND (:status IS NULL OR p.status = :status)
              AND (:supplierId IS NULL OR p.supplierId = :supplierId)
            ORDER BY p.createdAt DESC, p.id DESC
            """)
    Page<PurchaseOrder> search(
            @Param("warehouseIds") Collection<Long> warehouseIds,
            @Param("warehouseId") Long warehouseId,
            @Param("status") PurchaseOrderStatus status,
            @Param("supplierId") Long supplierId,
            Pageable pageable
    );

    boolean existsByPoNumber(String poNumber);

    long countByStatusIn(Collection<PurchaseOrderStatus> statuses);

    long countByWarehouseIdAndStatusIn(Long warehouseId, Collection<PurchaseOrderStatus> statuses);
}
