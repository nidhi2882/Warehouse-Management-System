package com.storesync.order;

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

public interface ShipmentRepository extends JpaRepository<Shipment, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Shipment s WHERE s.id = :id")
    Optional<Shipment> findForUpdateById(@Param("id") Long id);

    List<Shipment> findBySalesOrderIdOrderByIdAsc(Long salesOrderId);

    boolean existsBySalesOrderIdAndStatus(Long salesOrderId, ShipmentStatus status);

    boolean existsBySalesOrderIdAndWarehouseId(Long salesOrderId, Long warehouseId);

    @Query("""
            SELECT s FROM Shipment s
            WHERE (:warehouseIds IS NULL OR s.warehouseId IN :warehouseIds)
              AND (:warehouseId IS NULL OR s.warehouseId = :warehouseId)
              AND (:orderId IS NULL OR s.salesOrderId = :orderId)
              AND (:status IS NULL OR s.status = :status)
            ORDER BY s.createdAt DESC, s.id DESC
            """)
    Page<Shipment> search(
            @Param("warehouseIds") Collection<Long> warehouseIds,
            @Param("warehouseId") Long warehouseId,
            @Param("orderId") Long orderId,
            @Param("status") ShipmentStatus status,
            Pageable pageable
    );
}
