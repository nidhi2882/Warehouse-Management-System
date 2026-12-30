package com.storesync.inventory;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface StockMovementRepository extends JpaRepository<StockMovement, Long> {

    Page<StockMovement> findByProductIdAndWarehouseIdOrderByCreatedAtDescIdDesc(
            Long productId,
            Long warehouseId,
            Pageable pageable
    );

    Page<StockMovement> findByProductIdOrderByCreatedAtDescIdDesc(Long productId, Pageable pageable);

    @Query("""
            SELECT m FROM StockMovement m
            WHERE m.productId = :productId
              AND m.warehouseId IN :warehouseIds
            ORDER BY m.createdAt DESC, m.id DESC
            """)
    Page<StockMovement> findByProductIdAndWarehouseIdIn(
            @Param("productId") Long productId,
            @Param("warehouseIds") Collection<Long> warehouseIds,
            Pageable pageable
    );

    List<StockMovement> findByProductIdOrderByIdAsc(Long productId);
}
