package com.storesync.warehouse;

import com.storesync.common.audit.AuditService;
import com.storesync.common.exception.BusinessRuleException;
import com.storesync.common.exception.DataConflictException;
import com.storesync.common.exception.ResourceNotFoundException;
import com.storesync.common.util.TextUtils;
import com.storesync.inventory.InventoryStockCheckService;
import com.storesync.warehouse.dto.StorageLocationRequest;
import com.storesync.warehouse.dto.StorageLocationResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class StorageLocationServiceImpl implements StorageLocationService {

    private final StorageLocationRepository storageLocationRepository;
    private final WarehouseService warehouseService;
    private final WarehouseScopeService warehouseScopeService;
    private final InventoryStockCheckService inventoryStockCheckService;
    private final AuditService auditService;

    @Override
    @Transactional(readOnly = true)
    public List<StorageLocationResponse> listByWarehouse(
            Long warehouseId,
            LocationType type,
            boolean activeOnly,
            Long actorUserId
    ) {
        warehouseScopeService.assertAccess(actorUserId, warehouseId);
        warehouseService.assertWarehouseExists(warehouseId);

        List<StorageLocation> locations = (type != null)
                ? storageLocationRepository.findByWarehouseIdAndTypeOrderByCodeAsc(warehouseId, type)
                : storageLocationRepository.findByWarehouseIdOrderByCodeAsc(warehouseId);

        List<StorageLocationResponse> result = new ArrayList<>();
        for (StorageLocation loc : locations) {
            if (activeOnly && !loc.isActive()) {
                continue;
            }
            result.add(StorageLocationResponse.from(loc));
        }
        return result;
    }

    @Override
    @Transactional
    public StorageLocationResponse createStorageBin(Long warehouseId, StorageLocationRequest request, Long actorUserId) {
        warehouseScopeService.assertAccess(actorUserId, warehouseId);
        warehouseService.assertWarehouseExists(warehouseId);

        String code = request.code().trim().toUpperCase();
        if (storageLocationRepository.existsByWarehouseIdAndCodeIgnoreCase(warehouseId, code)) {
            throw new DataConflictException("Location code '" + code + "' already exists in warehouse " + warehouseId);
        }

        StorageLocation location = new StorageLocation(
                warehouseId,
                code,
                LocationType.STORAGE,
                TextUtils.trimToNull(request.zone()),
                TextUtils.trimToNull(request.rowNo()),
                TextUtils.trimToNull(request.shelf()),
                TextUtils.trimToNull(request.bin())
        );
        StorageLocation saved = storageLocationRepository.save(location);
        auditService.log(actorUserId, "CREATE_LOCATION", "STORAGE_LOCATION", saved.getId(), warehouseId,
                "Created storage bin " + saved.getCode());
        log.info("Created storage location id={}, code={}, warehouseId={}", saved.getId(), saved.getCode(), warehouseId);
        return StorageLocationResponse.from(saved);
    }

    @Override
    @Transactional
    public StorageLocationResponse updateStorageBin(Long locationId, StorageLocationRequest request, Long actorUserId) {
        StorageLocation location = storageLocationRepository.findById(locationId)
                .orElseThrow(() -> new ResourceNotFoundException("StorageLocation", locationId));

        Long warehouseId = location.getWarehouseId();
        warehouseScopeService.assertAccess(actorUserId, warehouseId);

        if (location.getType() != LocationType.STORAGE) {
            throw new BusinessRuleException("System location '" + location.getCode() + "' cannot be modified");
        }

        String code = request.code().trim().toUpperCase();
        if (storageLocationRepository.existsByWarehouseIdAndCodeIgnoreCaseAndIdNot(warehouseId, code, locationId)) {
            throw new DataConflictException("Location code '" + code + "' already exists in warehouse " + warehouseId);
        }

        location.setCode(code);
        location.setZone(TextUtils.trimToNull(request.zone()));
        location.setRowNo(TextUtils.trimToNull(request.rowNo()));
        location.setShelf(TextUtils.trimToNull(request.shelf()));
        location.setBin(TextUtils.trimToNull(request.bin()));

        StorageLocation saved = storageLocationRepository.save(location);
        auditService.log(actorUserId, "UPDATE_LOCATION", "STORAGE_LOCATION", saved.getId(), warehouseId,
                "Updated storage bin " + saved.getCode());
        return StorageLocationResponse.from(saved);
    }

    @Override
    @Transactional
    public StorageLocationResponse setActive(Long locationId, boolean active, Long actorUserId) {
        StorageLocation location = storageLocationRepository.findById(locationId)
                .orElseThrow(() -> new ResourceNotFoundException("StorageLocation", locationId));

        warehouseScopeService.assertAccess(actorUserId, location.getWarehouseId());

        if (location.getType() != LocationType.STORAGE && !active) {
            throw new BusinessRuleException("System location '" + location.getCode() + "' cannot be deactivated");
        }
        if (!active && inventoryStockCheckService.hasStockAtLocation(locationId)) {
            throw new BusinessRuleException("Cannot deactivate location '" + location.getCode() + "' while it holds stock");
        }

        location.setActive(active);
        StorageLocation saved = storageLocationRepository.save(location);
        auditService.log(actorUserId, active ? "ACTIVATE_LOCATION" : "DEACTIVATE_LOCATION",
                "STORAGE_LOCATION", saved.getId(), saved.getWarehouseId(), "Set location active=" + active);
        return StorageLocationResponse.from(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Long getSystemLocationId(Long warehouseId, LocationType type) {
        return storageLocationRepository.findByWarehouseIdAndType(warehouseId, type)
                .map(StorageLocation::getId)
                .orElseThrow(() -> new BusinessRuleException(
                        "System location of type " + type + " not found for warehouse " + warehouseId));
    }

    @Override
    @Transactional(readOnly = true)
    public StorageLocationResponse getById(Long locationId) {
        StorageLocation location = storageLocationRepository.findById(locationId)
                .orElseThrow(() -> new ResourceNotFoundException("StorageLocation", locationId));
        return StorageLocationResponse.from(location);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> findActiveStorageLocationIds(Long warehouseId) {
        List<Long> ids = new ArrayList<>();
        for (StorageLocation loc : storageLocationRepository.findByWarehouseIdAndTypeOrderByCodeAsc(
                warehouseId, LocationType.STORAGE)) {
            if (loc.isActive()) {
                ids.add(loc.getId());
            }
        }
        return ids;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> findAllStorageLocationIds(Long warehouseId) {
        List<Long> ids = new ArrayList<>();
        for (StorageLocation loc : storageLocationRepository.findByWarehouseIdAndTypeOrderByCodeAsc(
                warehouseId, LocationType.STORAGE)) {
            ids.add(loc.getId());
        }
        return ids;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, StorageLocationResponse> findByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, StorageLocationResponse> map = new HashMap<>();
        for (StorageLocation loc : storageLocationRepository.findAllById(ids)) {
            map.put(loc.getId(), StorageLocationResponse.from(loc));
        }
        return map;
    }
}
