package com.storesync.product;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ReorderLevelRepository extends JpaRepository<ReorderLevel, ReorderLevelId> {

    List<ReorderLevel> findByWarehouseIdOrderByProductIdAsc(Long warehouseId);
}
