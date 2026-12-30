package com.storesync.warehouse;

import com.storesync.warehouse.dto.StorageLocationRequest;
import com.storesync.warehouse.dto.StorageLocationResponse;

import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface StorageLocationService {

    List<StorageLocationResponse> listByWarehouse(Long warehouseId, LocationType type, boolean activeOnly, Long actorUserId);

    StorageLocationResponse createStorageBin(Long warehouseId, StorageLocationRequest request, Long actorUserId);

    StorageLocationResponse updateStorageBin(Long locationId, StorageLocationRequest request, Long actorUserId);

    StorageLocationResponse setActive(Long locationId, boolean active, Long actorUserId);

    Long getSystemLocationId(Long warehouseId, LocationType type);

    StorageLocationResponse getById(Long locationId);

    List<Long> findActiveStorageLocationIds(Long warehouseId);

    List<Long> findAllStorageLocationIds(Long warehouseId);

    Map<Long, StorageLocationResponse> findByIds(Collection<Long> ids);
}
