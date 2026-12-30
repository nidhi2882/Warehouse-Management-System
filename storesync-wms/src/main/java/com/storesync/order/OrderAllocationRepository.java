package com.storesync.order;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface OrderAllocationRepository extends JpaRepository<OrderAllocation, Long> {

    List<OrderAllocation> findByOrderItemIdOrderByIdAsc(Long orderItemId);

    List<OrderAllocation> findByOrderItemIdInOrderByIdAsc(Collection<Long> orderItemIds);

    void deleteByOrderItemIdInAndStatus(Collection<Long> orderItemIds, OrderAllocationStatus status);

    boolean existsByOrderItemIdInAndWarehouseIdIn(Collection<Long> orderItemIds, Collection<Long> warehouseIds);
}
