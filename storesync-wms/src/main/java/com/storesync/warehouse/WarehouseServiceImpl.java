package com.storesync.warehouse;

import com.storesync.common.audit.AuditService;
import com.storesync.common.exception.BusinessRuleException;
import com.storesync.common.exception.DataConflictException;
import com.storesync.common.exception.InvalidStateException;
import com.storesync.common.exception.ResourceNotFoundException;
import com.storesync.common.util.TextUtils;
import com.storesync.inventory.InventoryStockCheckService;
import com.storesync.user.UserAccessService;
import com.storesync.warehouse.dto.WarehouseRequest;
import com.storesync.warehouse.dto.WarehouseResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class WarehouseServiceImpl implements WarehouseService {

    private static final String RECEIVING_CODE = "RCV";
    private static final String IN_TRANSIT_CODE = "TRN";

    private final WarehouseRepository warehouseRepository;
    private final StorageLocationRepository storageLocationRepository;
    private final WarehouseScopeService warehouseScopeService;
    private final UserAccessService userAccessService;
    private final InventoryStockCheckService inventoryStockCheckService;
    private final AuditService auditService;

    @Override
    @Transactional
    public WarehouseResponse create(WarehouseRequest request, Long actorUserId) {
        String code = request.code().trim().toUpperCase();
        if (warehouseRepository.existsByCodeIgnoreCase(code)) {
            throw new DataConflictException("Warehouse code '" + code + "' already exists");
        }

        Warehouse warehouse = new Warehouse(
                code,
                request.name().trim(),
                TextUtils.trimToNull(request.address()),
                request.city().trim(),
                request.state().trim()
        );
        Warehouse saved = warehouseRepository.save(warehouse);

        storageLocationRepository.save(new StorageLocation(
                saved.getId(), RECEIVING_CODE, LocationType.RECEIVING, null, null, null, null));
        storageLocationRepository.save(new StorageLocation(
                saved.getId(), IN_TRANSIT_CODE, LocationType.IN_TRANSIT, null, null, null, null));

        auditService.log(actorUserId, "CREATE_WAREHOUSE", "WAREHOUSE", saved.getId(), saved.getId(),
                "Created warehouse " + saved.getCode() + " with RCV and TRN locations");
        log.info("Created warehouse id={}, code={}, city={}", saved.getId(), saved.getCode(), saved.getCity());
        return WarehouseResponse.from(saved);
    }

    @Override
    @Transactional
    public WarehouseResponse update(Long id, WarehouseRequest request, Long actorUserId) {
        Warehouse warehouse = warehouseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Warehouse", id));

        String code = request.code().trim().toUpperCase();
        if (warehouseRepository.existsByCodeIgnoreCaseAndIdNot(code, id)) {
            throw new DataConflictException("Warehouse code '" + code + "' already exists");
        }

        warehouse.setCode(code);
        warehouse.setName(request.name().trim());
        warehouse.setAddress(TextUtils.trimToNull(request.address()));
        warehouse.setCity(request.city().trim());
        warehouse.setState(request.state().trim());

        Warehouse saved = warehouseRepository.save(warehouse);
        auditService.log(actorUserId, "UPDATE_WAREHOUSE", "WAREHOUSE", saved.getId(), saved.getId(),
                "Updated warehouse " + saved.getCode());
        log.info("Updated warehouse id={}, code={}", saved.getId(), saved.getCode());
        return WarehouseResponse.from(saved);
    }

    @Override
    @Transactional
    public WarehouseResponse setActive(Long id, boolean active, Long actorUserId) {
        Warehouse warehouse = warehouseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Warehouse", id));
        if (!active && inventoryStockCheckService.hasStockInWarehouse(id)) {
            throw new BusinessRuleException("Cannot deactivate warehouse '" + warehouse.getCode() + "' while it holds stock");
        }
        warehouse.setActive(active);
        Warehouse saved = warehouseRepository.save(warehouse);
        auditService.log(actorUserId, active ? "ACTIVATE_WAREHOUSE" : "DEACTIVATE_WAREHOUSE",
                "WAREHOUSE", saved.getId(), saved.getId(), "Set warehouse active=" + active);
        log.info("Set warehouse active={} for id={}", active, id);
        return WarehouseResponse.from(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WarehouseResponse> listForUser(Long actorUserId, boolean activeOnly) {
        List<Warehouse> warehouses = activeOnly
                ? warehouseRepository.findAllByActiveTrueOrderByNameAsc()
                : warehouseRepository.findAllByOrderByNameAsc();

        if (userAccessService.isOwner(actorUserId)) {
            return warehouses.stream().map(WarehouseResponse::from).toList();
        }

        Set<Long> allowedIds = userAccessService.getAssignedWarehouseIds(actorUserId);
        return warehouses.stream()
                .filter(wh -> allowedIds.contains(wh.getId()))
                .map(WarehouseResponse::from)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public WarehouseResponse getById(Long id, Long actorUserId) {
        warehouseScopeService.assertAccess(actorUserId, id);
        Warehouse warehouse = warehouseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Warehouse", id));
        return WarehouseResponse.from(warehouse);
    }

    @Override
    @Transactional(readOnly = true)
    public void assertWarehouseExists(Long warehouseId) {
        if (!warehouseRepository.existsById(warehouseId)) {
            throw new ResourceNotFoundException("Warehouse", warehouseId);
        }
    }

    @Override
    @Transactional
    public Set<Warehouse> lockActiveWarehousesOrdered(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Set.of();
        }
        List<Long> sortedIds = ids.stream().distinct().sorted().toList();
        List<Warehouse> locked = warehouseRepository.findAllByIdInOrderByIdAscForUpdate(sortedIds);
        Map<Long, Warehouse> byId = new HashMap<>();
        for (Warehouse wh : locked) {
            byId.put(wh.getId(), wh);
        }
        for (Long id : sortedIds) {
            Warehouse wh = byId.get(id);
            if (wh == null) {
                throw new ResourceNotFoundException("Warehouse", id);
            }
            if (!wh.isActive()) {
                throw new InvalidStateException("Warehouse '" + wh.getCode() + "' is inactive");
            }
        }
        return new HashSet<>(locked);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, WarehouseResponse> findByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, WarehouseResponse> map = new HashMap<>();
        for (Warehouse warehouse : warehouseRepository.findAllById(ids)) {
            map.put(warehouse.getId(), WarehouseResponse.from(warehouse));
        }
        return map;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> findActiveWarehouseIdsInCity(String city) {
        if (city == null || city.isBlank()) {
            return List.of();
        }
        return warehouseRepository.findActiveIdsByCityIgnoreCase(city.trim());
    }
}
