package com.storesync.warehouse;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface StorageLocationRepository extends JpaRepository<StorageLocation, Long> {

    List<StorageLocation> findByWarehouseIdOrderByCodeAsc(Long warehouseId);

    List<StorageLocation> findByWarehouseIdAndTypeOrderByCodeAsc(Long warehouseId, LocationType type);

    Optional<StorageLocation> findByWarehouseIdAndType(Long warehouseId, LocationType type);

    boolean existsByWarehouseIdAndCodeIgnoreCase(Long warehouseId, String code);

    boolean existsByWarehouseIdAndCodeIgnoreCaseAndIdNot(Long warehouseId, String code, Long id);
}
