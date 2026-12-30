package com.storesync.warehouse;

import com.storesync.warehouse.dto.WarehouseRequest;
import com.storesync.warehouse.dto.WarehouseResponse;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

public interface WarehouseService {

    WarehouseResponse create(WarehouseRequest request, Long actorUserId);

    WarehouseResponse update(Long id, WarehouseRequest request, Long actorUserId);

    WarehouseResponse setActive(Long id, boolean active, Long actorUserId);

    List<WarehouseResponse> listForUser(Long actorUserId, boolean activeOnly);

    WarehouseResponse getById(Long id, Long actorUserId);

    void assertWarehouseExists(Long warehouseId);

    Set<Warehouse> lockActiveWarehousesOrdered(Collection<Long> ids);

    Map<Long, WarehouseResponse> findByIds(Collection<Long> ids);

    List<Long> findActiveWarehouseIdsInCity(String city);
}
