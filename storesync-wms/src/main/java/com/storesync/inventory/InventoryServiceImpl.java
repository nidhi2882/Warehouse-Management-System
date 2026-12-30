package com.storesync.inventory;

import com.storesync.common.api.PagedResponse;
import com.storesync.common.api.PaginationUtils;
import com.storesync.common.audit.AuditService;
import com.storesync.common.exception.BusinessRuleException;
import com.storesync.common.exception.InsufficientStockException;
import com.storesync.common.exception.ResourceNotFoundException;
import com.storesync.inventory.dto.LowStockItemResponse;
import com.storesync.inventory.dto.StockAdjustmentRequest;
import com.storesync.inventory.dto.StockItemResponse;
import com.storesync.inventory.dto.StockMovementResponse;
import com.storesync.inventory.dto.WarehouseStockSummaryResponse;
import com.storesync.product.ProductService;
import com.storesync.product.ReorderLevelService;
import com.storesync.product.dto.ProductResponse;
import com.storesync.product.dto.ReorderLevelResponse;
import com.storesync.user.UserAccessService;
import com.storesync.warehouse.LocationType;
import com.storesync.warehouse.StorageLocationService;
import com.storesync.warehouse.WarehouseScopeService;
import com.storesync.warehouse.WarehouseService;
import com.storesync.warehouse.dto.StorageLocationResponse;
import com.storesync.warehouse.dto.WarehouseResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class InventoryServiceImpl implements InventoryService {

    private final InventoryRepository inventoryRepository;
    private final StockMovementRepository stockMovementRepository;
    private final ProductService productService;
    private final ReorderLevelService reorderLevelService;
    private final WarehouseService warehouseService;
    private final StorageLocationService storageLocationService;
    private final WarehouseScopeService warehouseScopeService;
    private final UserAccessService userAccessService;
    private final AuditService auditService;

    @Override
    @Transactional
    public void receive(
            Long productId,
            Long warehouseId,
            Long locationId,
            int quantity,
            String referenceType,
            Long referenceId,
            Long actorUserId
    ) {
        validatePositiveQty(quantity);
        productService.assertProductExists(productId);
        warehouseService.assertWarehouseExists(warehouseId);

        StorageLocationResponse location = storageLocationService.getById(locationId);
        if (!location.warehouseId().equals(warehouseId)) {
            throw new BusinessRuleException("Location " + locationId + " does not belong to warehouse " + warehouseId);
        }

        Inventory inv = getOrCreateLockedInventory(productId, warehouseId, locationId);
        inv.setOnHand(inv.getOnHand() + quantity);
        inventoryRepository.save(inv);

        stockMovementRepository.save(new StockMovement(
                productId,
                warehouseId,
                null,
                locationId,
                quantity,
                MovementType.RECEIVE,
                null,
                referenceType,
                referenceId,
                actorUserId
        ));
        log.info("Received stock: productId={}, warehouseId={}, locationId={}, qty={}",
                productId, warehouseId, locationId, quantity);
    }

    @Override
    @Transactional
    public void move(
            Long productId,
            Long warehouseId,
            Long fromLocationId,
            Long toLocationId,
            int quantity,
            MovementType movementType,
            String referenceType,
            Long referenceId,
            Long actorUserId
    ) {
        validatePositiveQty(quantity);
        if (fromLocationId.equals(toLocationId)) {
            throw new BusinessRuleException("Source and destination locations must be different");
        }
        productService.assertProductExists(productId);
        warehouseService.assertWarehouseExists(warehouseId);

        StorageLocationResponse fromLocation = storageLocationService.getById(fromLocationId);
        StorageLocationResponse toLocation = storageLocationService.getById(toLocationId);
        if (!fromLocation.warehouseId().equals(warehouseId) || !toLocation.warehouseId().equals(warehouseId)) {
            throw new BusinessRuleException("Locations must belong to warehouse " + warehouseId);
        }
        if (!toLocation.active()) {
            throw new BusinessRuleException("Destination location '" + toLocation.code() + "' is inactive");
        }

        inventoryRepository.insertZeroRowIfAbsent(productId, warehouseId, toLocationId);
        Long firstLocId = Math.min(fromLocationId, toLocationId);
        Long secondLocId = Math.max(fromLocationId, toLocationId);

        Inventory first = inventoryRepository.findForUpdateByProductIdAndLocationId(productId, firstLocId)
                .orElse(null);
        Inventory second = inventoryRepository.findForUpdateByProductIdAndLocationId(productId, secondLocId)
                .orElse(null);

        Inventory fromInv = fromLocationId.equals(firstLocId) ? first : second;
        Inventory toInv = toLocationId.equals(firstLocId) ? first : second;

        if (fromInv == null || fromInv.getAvailable() < quantity) {
            int available = (fromInv == null) ? 0 : fromInv.getAvailable();
            throw new InsufficientStockException(
                    "Insufficient available stock at location " + fromLocationId
                            + ": available=" + available + ", requested=" + quantity);
        }

        fromInv.setOnHand(fromInv.getOnHand() - quantity);
        toInv.setOnHand(toInv.getOnHand() + quantity);
        inventoryRepository.save(fromInv);
        inventoryRepository.save(toInv);

        stockMovementRepository.save(new StockMovement(
                productId,
                warehouseId,
                fromLocationId,
                toLocationId,
                quantity,
                movementType,
                null,
                referenceType,
                referenceId,
                actorUserId
        ));
        log.info("Moved stock ({}): productId={}, warehouseId={}, from={}, to={}, qty={}",
                movementType, productId, warehouseId, fromLocationId, toLocationId, quantity);
    }

    @Override
    @Transactional
    public void reserve(
            Long productId,
            Long warehouseId,
            int quantity,
            String referenceType,
            Long referenceId,
            Long actorUserId
    ) {
        validatePositiveQty(quantity);
        productService.assertProductExists(productId);
        warehouseService.assertWarehouseExists(warehouseId);

        List<Long> storageLocationIds = storageLocationService.findActiveStorageLocationIds(warehouseId);
        if (storageLocationIds.isEmpty()) {
            throw new InsufficientStockException(
                    "No active storage locations with stock for product " + productId + " in warehouse " + warehouseId);
        }

        List<Inventory> rows = inventoryRepository.findForUpdateByProductAndLocations(
                productId, warehouseId, storageLocationIds);

        int totalAvailable = 0;
        for (Inventory inv : rows) {
            totalAvailable += inv.getAvailable();
        }
        if (totalAvailable < quantity) {
            throw new InsufficientStockException(
                    "Insufficient stock for product " + productId + " in warehouse " + warehouseId
                            + ": available=" + totalAvailable + ", requested=" + quantity);
        }

        int remaining = quantity;
        for (Inventory inv : rows) {
            if (remaining == 0) {
                break;
            }
            int available = inv.getAvailable();
            if (available <= 0) {
                continue;
            }
            int take = Math.min(remaining, available);
            inv.setReserved(inv.getReserved() + take);
            inventoryRepository.save(inv);

            stockMovementRepository.save(new StockMovement(
                    productId,
                    warehouseId,
                    inv.getLocationId(),
                    null,
                    take,
                    MovementType.RESERVE,
                    null,
                    referenceType,
                    referenceId,
                    actorUserId
            ));
            remaining -= take;
        }
        log.info("Reserved stock: productId={}, warehouseId={}, qty={}", productId, warehouseId, quantity);
    }

    @Override
    @Transactional
    public void release(
            Long productId,
            Long warehouseId,
            int quantity,
            String referenceType,
            Long referenceId,
            Long actorUserId
    ) {
        validatePositiveQty(quantity);
        List<Long> storageLocationIds = storageLocationService.findAllStorageLocationIds(warehouseId);
        if (storageLocationIds.isEmpty()) {
            throw new BusinessRuleException("No storage locations found for warehouse " + warehouseId);
        }

        List<Inventory> rows = inventoryRepository.findForUpdateByProductAndLocations(
                productId, warehouseId, storageLocationIds);

        int totalReserved = 0;
        for (Inventory inv : rows) {
            totalReserved += inv.getReserved();
        }
        if (totalReserved < quantity) {
            throw new BusinessRuleException(
                    "Cannot release " + quantity + " units; only " + totalReserved + " reserved");
        }

        int remaining = quantity;
        for (Inventory inv : rows) {
            if (remaining == 0) {
                break;
            }
            if (inv.getReserved() <= 0) {
                continue;
            }
            int releaseQty = Math.min(remaining, inv.getReserved());
            inv.setReserved(inv.getReserved() - releaseQty);
            inventoryRepository.save(inv);

            stockMovementRepository.save(new StockMovement(
                    productId,
                    warehouseId,
                    inv.getLocationId(),
                    null,
                    releaseQty,
                    MovementType.RELEASE,
                    null,
                    referenceType,
                    referenceId,
                    actorUserId
            ));
            remaining -= releaseQty;
        }
        log.info("Released reservation: productId={}, warehouseId={}, qty={}", productId, warehouseId, quantity);
    }

    @Override
    @Transactional
    public void deduct(
            Long productId,
            Long warehouseId,
            int quantity,
            String referenceType,
            Long referenceId,
            Long actorUserId
    ) {
        validatePositiveQty(quantity);
        List<Long> storageLocationIds = storageLocationService.findAllStorageLocationIds(warehouseId);
        if (storageLocationIds.isEmpty()) {
            throw new InsufficientStockException("No storage stock found for warehouse " + warehouseId);
        }

        List<Inventory> rows = inventoryRepository.findForUpdateByProductAndLocations(
                productId, warehouseId, storageLocationIds);

        int totalReserved = 0;
        for (Inventory inv : rows) {
            totalReserved += inv.getReserved();
        }
        if (totalReserved < quantity) {
            throw new InsufficientStockException(
                    "Cannot deduct " + quantity + " reserved units; only " + totalReserved + " reserved");
        }

        int remaining = quantity;
        for (Inventory inv : rows) {
            if (remaining == 0) {
                break;
            }
            if (inv.getReserved() <= 0) {
                continue;
            }
            int take = Math.min(remaining, inv.getReserved());
            if (inv.getOnHand() < take) {
                throw new InsufficientStockException("On-hand stock lower than reserved at location " + inv.getLocationId());
            }
            inv.setReserved(inv.getReserved() - take);
            inv.setOnHand(inv.getOnHand() - take);
            inventoryRepository.save(inv);

            stockMovementRepository.save(new StockMovement(
                    productId,
                    warehouseId,
                    inv.getLocationId(),
                    null,
                    take,
                    MovementType.DEDUCT,
                    null,
                    referenceType,
                    referenceId,
                    actorUserId
            ));
            remaining -= take;
        }
        log.info("Deducted stock: productId={}, warehouseId={}, qty={}", productId, warehouseId, quantity);
    }

    @Override
    @Transactional
    public StockItemResponse adjust(Long warehouseId, StockAdjustmentRequest request, Long actorUserId) {
        warehouseScopeService.assertAccess(actorUserId, warehouseId);
        warehouseService.assertWarehouseExists(warehouseId);
        productService.assertProductExists(request.productId());

        if (request.quantity() == 0) {
            throw new BusinessRuleException("Adjustment quantity cannot be 0");
        }

        StorageLocationResponse location = storageLocationService.getById(request.locationId());
        if (!location.warehouseId().equals(warehouseId)) {
            throw new BusinessRuleException("Location " + request.locationId() + " does not belong to warehouse " + warehouseId);
        }
        if (location.type() != LocationType.STORAGE) {
            throw new BusinessRuleException("Manual adjustments are only allowed on STORAGE locations");
        }
        if (request.quantity() > 0 && !location.active()) {
            throw new BusinessRuleException("Cannot add stock to an inactive storage location");
        }

        Inventory inv = getOrCreateLockedInventory(request.productId(), warehouseId, request.locationId());
        int newOnHand = inv.getOnHand() + request.quantity();
        if (newOnHand < 0) {
            throw new InsufficientStockException(
                    "Adjustment would make stock negative (onHand=" + inv.getOnHand()
                            + ", adjustment=" + request.quantity() + ")");
        }
        if (newOnHand < inv.getReserved()) {
            throw new InsufficientStockException(
                    "Adjustment would drop on-hand (" + newOnHand + ") below reserved (" + inv.getReserved() + ")");
        }

        inv.setOnHand(newOnHand);
        Inventory saved = inventoryRepository.save(inv);

        String reasonText = (request.note() != null && !request.note().isBlank())
                ? request.reason().name() + ": " + request.note().trim()
                : request.reason().name();

        Long fromLoc = request.quantity() < 0 ? request.locationId() : null;
        Long toLoc = request.quantity() > 0 ? request.locationId() : null;

        stockMovementRepository.save(new StockMovement(
                request.productId(),
                warehouseId,
                fromLoc,
                toLoc,
                Math.abs(request.quantity()),
                MovementType.ADJUST,
                reasonText,
                "MANUAL_ADJUSTMENT",
                saved.getId(),
                actorUserId
        ));

        auditService.log(actorUserId, "ADJUST_STOCK", "INVENTORY", saved.getId(), warehouseId,
                "productId=" + request.productId()
                        + ", locationId=" + request.locationId() + ", qty=" + request.quantity()
                        + ", reason=" + reasonText);
        log.info("Adjusted stock: warehouseId={}, productId={}, locationId={}, qty={}, newOnHand={}",
                warehouseId, request.productId(), request.locationId(), request.quantity(), newOnHand);

        ProductResponse product = productService.findByIds(List.of(request.productId())).get(request.productId());
        return toStockItemResponse(saved, location, product);
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<StockItemResponse> getWarehouseStock(
            Long warehouseId,
            Long productId,
            Long locationId,
            Integer page,
            Integer size,
            Long actorUserId
    ) {
        warehouseScopeService.assertAccess(actorUserId, warehouseId);
        warehouseService.assertWarehouseExists(warehouseId);

        Pageable pageable = PaginationUtils.toPageable(page, size);
        Page<Inventory> stockPage = inventoryRepository.findWarehouseStock(warehouseId, productId, locationId, pageable);

        Set<Long> productIds = new HashSet<>();
        Set<Long> locationIds = new HashSet<>();
        for (Inventory inv : stockPage.getContent()) {
            productIds.add(inv.getProductId());
            locationIds.add(inv.getLocationId());
        }

        Map<Long, ProductResponse> productsById = productService.findByIds(productIds);
        Map<Long, StorageLocationResponse> locationsById = storageLocationService.findByIds(locationIds);

        Page<StockItemResponse> mapped = stockPage.map(inv -> toStockItemResponse(
                inv,
                locationsById.get(inv.getLocationId()),
                productsById.get(inv.getProductId())
        ));
        return PagedResponse.from(mapped);
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<WarehouseStockSummaryResponse> getStockSummary(Long productId, Integer page, Integer size) {
        Pageable pageable = PaginationUtils.toPageable(page, size);

        List<Inventory> rows;
        if (productId != null) {
            productService.assertProductExists(productId);
            rows = inventoryRepository.findByProductId(productId);
        } else {
            rows = inventoryRepository.findAll();
        }

        Set<Long> warehouseIds = new HashSet<>();
        Set<Long> productIds = new HashSet<>();
        Set<Long> locationIds = new HashSet<>();
        for (Inventory inv : rows) {
            warehouseIds.add(inv.getWarehouseId());
            productIds.add(inv.getProductId());
            locationIds.add(inv.getLocationId());
        }

        Map<Long, WarehouseResponse> warehousesById = warehouseService.findByIds(warehouseIds);
        Map<Long, ProductResponse> productsById = productService.findByIds(productIds);
        Map<Long, StorageLocationResponse> locationsById = storageLocationService.findByIds(locationIds);

        Map<String, SummaryAccumulator> grouped = new LinkedHashMap<>();
        for (Inventory inv : rows) {
            StorageLocationResponse loc = locationsById.get(inv.getLocationId());
            if (loc == null) {
                continue;
            }
            String key = inv.getWarehouseId() + ":" + inv.getProductId();
            SummaryAccumulator acc = grouped.computeIfAbsent(
                    key, k -> new SummaryAccumulator(inv.getWarehouseId(), inv.getProductId()));
            if (loc.type() == LocationType.STORAGE) {
                acc.onHand += inv.getOnHand();
                acc.reserved += inv.getReserved();
            } else if (loc.type() == LocationType.RECEIVING) {
                acc.receivingQty += inv.getOnHand();
            }
        }

        List<WarehouseStockSummaryResponse> allItems = new ArrayList<>();
        for (SummaryAccumulator acc : grouped.values()) {
            WarehouseResponse wh = warehousesById.get(acc.warehouseId);
            ProductResponse prod = productsById.get(acc.productId);
            allItems.add(new WarehouseStockSummaryResponse(
                    acc.warehouseId,
                    wh != null ? wh.code() : null,
                    wh != null ? wh.name() : null,
                    acc.productId,
                    prod != null ? prod.sku() : null,
                    prod != null ? prod.name() : null,
                    acc.onHand,
                    acc.reserved,
                    acc.onHand - acc.reserved,
                    acc.receivingQty
            ));
        }

        allItems.sort(Comparator
                .comparing(WarehouseStockSummaryResponse::warehouseName, Comparator.nullsLast(String::compareTo))
                .thenComparing(WarehouseStockSummaryResponse::productSku, Comparator.nullsLast(String::compareTo)));

        return PagedResponse.fromList(allItems, pageable.getPageNumber(), pageable.getPageSize());
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<LowStockItemResponse> getLowStock(
            Long warehouseId,
            Integer page,
            Integer size,
            Long actorUserId
    ) {
        warehouseScopeService.assertAccess(actorUserId, warehouseId);
        warehouseService.assertWarehouseExists(warehouseId);
        Pageable pageable = PaginationUtils.toPageable(page, size);

        List<ReorderLevelResponse> reorderLevels = reorderLevelService.listByWarehouse(warehouseId, actorUserId);
        if (reorderLevels.isEmpty()) {
            return new PagedResponse<>(List.of(), pageable.getPageNumber(), pageable.getPageSize(), 0, 0);
        }

        List<Inventory> warehouseInventory = inventoryRepository.findByWarehouseId(warehouseId);
        Set<Long> storageLocationIds = new HashSet<>(storageLocationService.findActiveStorageLocationIds(warehouseId));

        Map<Long, Integer> availableByProduct = new HashMap<>();
        for (Inventory inv : warehouseInventory) {
            if (!storageLocationIds.contains(inv.getLocationId())) {
                continue;
            }
            availableByProduct.merge(inv.getProductId(), inv.getAvailable(), Integer::sum);
        }

        List<LowStockItemResponse> lowItems = new ArrayList<>();
        for (ReorderLevelResponse rl : reorderLevels) {
            int available = availableByProduct.getOrDefault(rl.productId(), 0);
            if (available <= rl.level()) {
                lowItems.add(new LowStockItemResponse(
                        rl.productId(),
                        rl.productSku(),
                        rl.productName(),
                        warehouseId,
                        available,
                        rl.level(),
                        rl.level() - available
                ));
            }
        }

        lowItems.sort(Comparator.comparingInt(LowStockItemResponse::deficit).reversed()
                .thenComparing(LowStockItemResponse::productSku));

        return PagedResponse.fromList(lowItems, pageable.getPageNumber(), pageable.getPageSize());
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<StockMovementResponse> getProductMovements(
            Long productId,
            Long warehouseId,
            Integer page,
            Integer size,
            Long actorUserId
    ) {
        productService.assertProductExists(productId);
        Pageable pageable = PaginationUtils.toPageable(page, size);

        Page<StockMovement> movementsPage;
        if (warehouseId != null) {
            warehouseScopeService.assertAccess(actorUserId, warehouseId);
            warehouseService.assertWarehouseExists(warehouseId);
            movementsPage = stockMovementRepository.findByProductIdAndWarehouseIdOrderByCreatedAtDescIdDesc(
                    productId, warehouseId, pageable);
        } else if (userAccessService.isOwner(actorUserId)) {
            movementsPage = stockMovementRepository.findByProductIdOrderByCreatedAtDescIdDesc(productId, pageable);
        } else {
            Set<Long> assignedWarehouses = userAccessService.getAssignedWarehouseIds(actorUserId);
            if (assignedWarehouses.isEmpty()) {
                return new PagedResponse<>(List.of(), pageable.getPageNumber(), pageable.getPageSize(), 0, 0);
            }
            movementsPage = stockMovementRepository.findByProductIdAndWarehouseIdIn(
                    productId, assignedWarehouses, pageable);
        }

        Set<Long> locationIds = new HashSet<>();
        for (StockMovement m : movementsPage.getContent()) {
            if (m.getFromLocation() != null) {
                locationIds.add(m.getFromLocation());
            }
            if (m.getToLocation() != null) {
                locationIds.add(m.getToLocation());
            }
        }
        Map<Long, StorageLocationResponse> locationsById = storageLocationService.findByIds(locationIds);

        Page<StockMovementResponse> mapped = movementsPage.map(m -> {
            StorageLocationResponse fromLoc = m.getFromLocation() != null ? locationsById.get(m.getFromLocation()) : null;
            StorageLocationResponse toLoc = m.getToLocation() != null ? locationsById.get(m.getToLocation()) : null;
            return new StockMovementResponse(
                    m.getId(),
                    m.getProductId(),
                    m.getWarehouseId(),
                    m.getFromLocation(),
                    fromLoc != null ? fromLoc.code() : null,
                    m.getToLocation(),
                    toLoc != null ? toLoc.code() : null,
                    m.getQuantity(),
                    m.getMovementType(),
                    m.getReason(),
                    m.getReferenceType(),
                    m.getReferenceId(),
                    m.getPerformedBy(),
                    m.getCreatedAt()
            );
        });
        return PagedResponse.from(mapped);
    }

    @Override
    @Transactional(readOnly = true)
    public int getAvailableStock(Long productId, Long warehouseId) {
        List<Long> storageLocationIds = storageLocationService.findActiveStorageLocationIds(warehouseId);
        if (storageLocationIds.isEmpty()) {
            return 0;
        }
        int available = 0;
        for (Inventory inv : inventoryRepository.findByWarehouseId(warehouseId)) {
            if (inv.getProductId().equals(productId) && storageLocationIds.contains(inv.getLocationId())) {
                available += inv.getAvailable();
            }
        }
        return available;
    }

    private Inventory getOrCreateLockedInventory(Long productId, Long warehouseId, Long locationId) {
        inventoryRepository.insertZeroRowIfAbsent(productId, warehouseId, locationId);
        return inventoryRepository.findForUpdateByProductIdAndLocationId(productId, locationId)
                .orElseThrow(() -> new ResourceNotFoundException("Inventory", productId + ":" + locationId));
    }

    private void validatePositiveQty(int quantity) {
        if (quantity <= 0) {
            throw new BusinessRuleException("Quantity must be greater than 0");
        }
    }

    private StockItemResponse toStockItemResponse(
            Inventory inv,
            StorageLocationResponse loc,
            ProductResponse product
    ) {
        return new StockItemResponse(
                inv.getId(),
                inv.getWarehouseId(),
                inv.getLocationId(),
                loc != null ? loc.code() : null,
                loc != null ? loc.type() : null,
                inv.getProductId(),
                product != null ? product.sku() : null,
                product != null ? product.name() : null,
                inv.getOnHand(),
                inv.getReserved(),
                inv.getAvailable(),
                inv.getUpdatedAt()
        );
    }

    private static class SummaryAccumulator {
        private final Long warehouseId;
        private final Long productId;
        private int onHand;
        private int reserved;
        private int receivingQty;

        private SummaryAccumulator(Long warehouseId, Long productId) {
            this.warehouseId = warehouseId;
            this.productId = productId;
        }
    }
}
