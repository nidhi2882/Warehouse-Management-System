package com.storesync.inventory;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface InventoryRepository extends JpaRepository<Inventory, Long> {

    @Modifying
    @Query(value = """
            INSERT INTO inventory (product_id, warehouse_id, location_id, on_hand, reserved, version, updated_at)
            VALUES (:productId, :warehouseId, :locationId, 0, 0, 0, now())
            ON CONFLICT (product_id, location_id) DO NOTHING
            """, nativeQuery = true)
    void insertZeroRowIfAbsent(
            @Param("productId") Long productId,
            @Param("warehouseId") Long warehouseId,
            @Param("locationId") Long locationId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Inventory i WHERE i.productId = :productId AND i.locationId = :locationId")
    Optional<Inventory> findForUpdateByProductIdAndLocationId(
            @Param("productId") Long productId,
            @Param("locationId") Long locationId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT i FROM Inventory i
            WHERE i.productId = :productId
              AND i.warehouseId = :warehouseId
              AND i.locationId IN :locationIds
            ORDER BY i.locationId ASC
            """)
    List<Inventory> findForUpdateByProductAndLocations(
            @Param("productId") Long productId,
            @Param("warehouseId") Long warehouseId,
            @Param("locationIds") Collection<Long> locationIds
    );

    @Query("""
            SELECT i FROM Inventory i
            WHERE i.warehouseId = :warehouseId
              AND (:productId IS NULL OR i.productId = :productId)
              AND (:locationId IS NULL OR i.locationId = :locationId)
            ORDER BY i.productId ASC, i.locationId ASC
            """)
    Page<Inventory> findWarehouseStock(
            @Param("warehouseId") Long warehouseId,
            @Param("productId") Long productId,
            @Param("locationId") Long locationId,
            Pageable pageable
    );

    List<Inventory> findByWarehouseId(Long warehouseId);

    List<Inventory> findByProductId(Long productId);

    boolean existsByLocationIdAndOnHandGreaterThan(Long locationId, int threshold);

    boolean existsByWarehouseIdAndOnHandGreaterThan(Long warehouseId, int threshold);
}
