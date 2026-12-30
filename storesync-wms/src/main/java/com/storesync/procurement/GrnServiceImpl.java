package com.storesync.procurement;

import com.storesync.common.api.PagedResponse;
import com.storesync.common.api.PaginationUtils;
import com.storesync.common.audit.AuditService;
import com.storesync.common.exception.BusinessRuleException;
import com.storesync.common.exception.InvalidStateException;
import com.storesync.common.exception.ResourceNotFoundException;
import com.storesync.common.util.TextUtils;
import com.storesync.inventory.InventoryService;
import com.storesync.procurement.dto.DamageReportRequest;
import com.storesync.procurement.dto.DamageReportResponse;
import com.storesync.procurement.dto.GrnRequest;
import com.storesync.procurement.dto.GrnRequest.GrnLineRequest;
import com.storesync.procurement.dto.GrnResponse;
import com.storesync.task.TaskService;
import com.storesync.task.TaskType;
import com.storesync.task.dto.CreateTaskCommand;
import com.storesync.user.UserAccessService;
import com.storesync.warehouse.LocationType;
import com.storesync.warehouse.StorageLocationService;
import com.storesync.warehouse.WarehouseScopeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class GrnServiceImpl implements GrnService {

    private final GrnRepository grnRepository;
    private final GrnLineRepository grnLineRepository;
    private final DamageReportRepository damageReportRepository;
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final PoItemRepository poItemRepository;
    private final WarehouseScopeService warehouseScopeService;
    private final UserAccessService userAccessService;
    private final AuditService auditService;
    private final InventoryService inventoryService;
    private final TaskService taskService;
    private final StorageLocationService storageLocationService;

    @Override
    @Transactional
    public GrnResponse create(Long poId, GrnRequest request, Long actorUserId) {
        PurchaseOrder po = purchaseOrderRepository.findById(poId)
                .orElseThrow(() -> new ResourceNotFoundException("PurchaseOrder", poId));
        warehouseScopeService.assertAccess(actorUserId, po.getWarehouseId());

        if (po.getStatus() != PurchaseOrderStatus.SENT && po.getStatus() != PurchaseOrderStatus.PARTIALLY_RECEIVED) {
            throw new InvalidStateException(
                    "GRN can only be created against a SENT or PARTIALLY_RECEIVED PO (current: " + po.getStatus() + ")");
        }

        Map<Long, PoItem> poItemsById = validateAndMapLines(po.getId(), request.lines());

        String grnNumber = "GRN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        Grn grn = new Grn(grnNumber, po.getId(), po.getWarehouseId(), actorUserId, TextUtils.trimToNull(request.remarks()));
        Grn saved = grnRepository.save(grn);

        List<GrnLine> savedLines = saveLines(saved.getId(), request.lines(), poItemsById);
        auditService.log(actorUserId, "CREATE_GRN", "GRN", saved.getId(), saved.getWarehouseId(),
                "Created GRN " + saved.getGrnNumber() + " for PO " + po.getPoNumber());
        log.info("Created GRN id={}, grnNumber={}, poId={}", saved.getId(), saved.getGrnNumber(), po.getId());
        return GrnResponse.from(saved, savedLines, Map.of());
    }

    @Override
    @Transactional
    public GrnResponse update(Long grnId, GrnRequest request, Long actorUserId) {
        Grn grn = grnRepository.findForUpdateById(grnId)
                .orElseThrow(() -> new ResourceNotFoundException("GRN", grnId));
        warehouseScopeService.assertAccess(actorUserId, grn.getWarehouseId());

        if (grn.getStatus() != GrnStatus.DRAFT) {
            throw new InvalidStateException("Only DRAFT GRNs can be edited (current: " + grn.getStatus() + ")");
        }

        Map<Long, PoItem> poItemsById = validateAndMapLines(grn.getPoId(), request.lines());
        grn.setRemarks(TextUtils.trimToNull(request.remarks()));
        Grn saved = grnRepository.save(grn);

        grnLineRepository.deleteByGrnId(saved.getId());
        grnLineRepository.flush();
        List<GrnLine> savedLines = saveLines(saved.getId(), request.lines(), poItemsById);

        auditService.log(actorUserId, "UPDATE_GRN", "GRN", saved.getId(), saved.getWarehouseId(),
                "Updated GRN " + saved.getGrnNumber());
        return GrnResponse.from(saved, savedLines, Map.of());
    }

    @Override
    @Transactional
    public GrnResponse cancel(Long grnId, Long actorUserId) {
        Grn grn = grnRepository.findForUpdateById(grnId)
                .orElseThrow(() -> new ResourceNotFoundException("GRN", grnId));
        warehouseScopeService.assertAccess(actorUserId, grn.getWarehouseId());

        if (grn.getStatus() == GrnStatus.CANCELLED) {
            throw new InvalidStateException("GRN is already CANCELLED");
        }
        grn.getStatus().assertCanMoveTo(GrnStatus.CANCELLED);
        grn.setStatus(GrnStatus.CANCELLED);
        Grn saved = grnRepository.save(grn);

        auditService.log(actorUserId, "CANCEL_GRN", "GRN", saved.getId(), saved.getWarehouseId(),
                "Cancelled DRAFT GRN " + saved.getGrnNumber());
        List<GrnLine> lines = grnLineRepository.findByGrnIdOrderByIdAsc(saved.getId());
        return GrnResponse.from(saved, lines, loadReportsByLine(lines));
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<GrnResponse> list(
            Long warehouseId,
            Long poId,
            GrnStatus status,
            Integer page,
            Integer size,
            Long actorUserId
    ) {
        Pageable pageable = PaginationUtils.toPageable(page, size);
        Page<Grn> result;

        if (warehouseId != null) {
            warehouseScopeService.assertAccess(actorUserId, warehouseId);
            result = grnRepository.search(null, warehouseId, poId, status, pageable);
        } else if (userAccessService.isOwner(actorUserId)) {
            result = grnRepository.search(null, null, poId, status, pageable);
        } else {
            Set<Long> allowedWarehouses = userAccessService.getAssignedWarehouseIds(actorUserId);
            if (allowedWarehouses.isEmpty()) {
                return new PagedResponse<>(List.of(), pageable.getPageNumber(), pageable.getPageSize(), 0, 0);
            }
            result = grnRepository.search(allowedWarehouses, null, poId, status, pageable);
        }

        Page<GrnResponse> mapped = result.map(grn -> {
            List<GrnLine> lines = grnLineRepository.findByGrnIdOrderByIdAsc(grn.getId());
            return GrnResponse.from(grn, lines, loadReportsByLine(lines));
        });
        return PagedResponse.from(mapped);
    }

    @Override
    @Transactional(readOnly = true)
    public GrnResponse getById(Long grnId, Long actorUserId) {
        Grn grn = grnRepository.findById(grnId)
                .orElseThrow(() -> new ResourceNotFoundException("GRN", grnId));
        warehouseScopeService.assertAccess(actorUserId, grn.getWarehouseId());
        List<GrnLine> lines = grnLineRepository.findByGrnIdOrderByIdAsc(grn.getId());
        return GrnResponse.from(grn, lines, loadReportsByLine(lines));
    }

    @Override
    @Transactional
    public DamageReportResponse addDamageReport(Long grnLineId, DamageReportRequest request, Long actorUserId) {
        GrnLine line = grnLineRepository.findById(grnLineId)
                .orElseThrow(() -> new ResourceNotFoundException("GrnLine", grnLineId));
        Grn grn = grnRepository.findById(line.getGrnId())
                .orElseThrow(() -> new ResourceNotFoundException("GRN", line.getGrnId()));
        warehouseScopeService.assertAccess(actorUserId, grn.getWarehouseId());

        if (line.getDamagedQty() <= 0) {
            throw new BusinessRuleException("GRN line has no damaged quantity recorded");
        }

        DamageReport saved = damageReportRepository.save(new DamageReport(
                grnLineId,
                request.quantity(),
                TextUtils.trimToNull(request.reason()),
                TextUtils.trimToNull(request.description()),
                TextUtils.trimToNull(request.photoUrl()),
                actorUserId
        ));
        auditService.log(actorUserId, "ADD_DAMAGE_REPORT", "GRN_LINE", grnLineId, grn.getWarehouseId(),
                "Reported damaged qty=" + request.quantity() + ", reason=" + saved.getReason());
        return DamageReportResponse.from(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DamageReportResponse> listDamageReports(Long grnLineId, Long actorUserId) {
        GrnLine line = grnLineRepository.findById(grnLineId)
                .orElseThrow(() -> new ResourceNotFoundException("GrnLine", grnLineId));
        Grn grn = grnRepository.findById(line.getGrnId())
                .orElseThrow(() -> new ResourceNotFoundException("GRN", line.getGrnId()));
        warehouseScopeService.assertAccess(actorUserId, grn.getWarehouseId());
        return damageReportRepository.findByGrnLineIdOrderByIdAsc(grnLineId).stream()
                .map(DamageReportResponse::from)
                .toList();
    }

    // ---- TODO: hand-written GRN confirm (lock PO FOR UPDATE, receive accepted -> RCV, update po_items, recompute PO, create PUTAWAY tasks) ----

    @Override
    @Transactional
    public GrnResponse confirm(Long grnId, Long actorUserId) {
        //find grn
        Grn grn = grnRepository.findForUpdateById(grnId)
                .orElseThrow(() -> new ResourceNotFoundException("GRN", grnId));
        warehouseScopeService.assertAccess(actorUserId,grn.getWarehouseId());
        PurchaseOrder po = purchaseOrderRepository.findForUpdateById(grn.getPoId())
                .orElseThrow(() -> new ResourceNotFoundException("PurchaseOrder", grn.getPoId()));
        if(po.getStatus()!=PurchaseOrderStatus.PARTIALLY_RECEIVED && po.getStatus()!=PurchaseOrderStatus.SENT){
            throw new InvalidStateException("GRN cannot be confirmed with this state");
        }
        if(grn.getStatus()==GrnStatus.CONFIRMED){
            throw new InvalidStateException("Confirmed GRN cannot be confirmed again");
        }
        grn.getStatus().assertCanMoveTo(GrnStatus.CONFIRMED);
        List<GrnLine> lines = grnLineRepository.findByGrnIdOrderByIdAsc(grn.getId());
        if (lines.isEmpty()) {
            throw new BusinessRuleException("GRN lines cannot be empty");
        }
        Map<Long,PoItem> poItemsById = new HashMap<>();
        for(PoItem item : poItemRepository.findByPoIdOrderByIdAsc(po.getId())){
            poItemsById.put(item.getId(),item);
        }
        Long rcvLocId = storageLocationService.getSystemLocationId(grn.getWarehouseId(), LocationType.RECEIVING);

        for(GrnLine line : lines){
            PoItem item = poItemsById.get(line.getPoItemId());
            if(item == null) {
                throw new BusinessRuleException("PO item " + line.getPoItemId() + " does not belong to PO " + po.getId());
            }
            if(line.getReceivedQty()!=line.getAcceptedQty() + line.getDamagedQty()){
                throw new BusinessRuleException("receivedQty must equal acceptedQty + damagedQty for line " + line.getId());
            }
            if (item.getReceivedQty() + line.getAcceptedQty() > item.getOrderedQty()) {
                throw new BusinessRuleException("Over-receipt for product " + line.getProductId());
            }
            //enter in inventory
            if(line.getAcceptedQty()>0) {
                inventoryService.receive(
                        line.getProductId(),
                        grn.getWarehouseId(),
                        rcvLocId,
                        line.getAcceptedQty(),
                        "GRN_LINE",
                        line.getId(),
                        actorUserId
                );
                //update the item's quantity
                item.setReceivedQty(item.getReceivedQty() + line.getAcceptedQty());
                //create the putaway task
                taskService.createTask(new CreateTaskCommand(
                        TaskType.PUTAWAY,
                        grn.getWarehouseId(),
                        line.getProductId(),
                        line.getAcceptedQty(),
                        rcvLocId,
                        null,
                        null,
                        actorUserId,
                        "GRN_LINE",
                        line.getId(),
                        "Putaway from " + grn.getGrnNumber()
                ));
            }
        }
        poItemRepository.saveAll(poItemsById.values());
        PurchaseOrderStatus next = recomputePoStatus(poItemsById.values());
        if(next!=po.getStatus()){
            po.getStatus().assertCanMoveTo(next);
            po.setStatus(next);
            purchaseOrderRepository.save(po);
        }
        grn.setStatus(GrnStatus.CONFIRMED);
        grn.setReceivedBy(actorUserId);
        grn.setReceivedAt(OffsetDateTime.now());
        Grn saved = grnRepository.save(grn);
        auditService.log(actorUserId, "CONFIRM_GRN", "GRN", saved.getId(), saved.getWarehouseId(),
                "Confirmed GRN " + saved.getGrnNumber() + " (PO status -> " + po.getStatus() + ")");
        return GrnResponse.from(saved, lines, loadReportsByLine(lines));
    }

    private PurchaseOrderStatus recomputePoStatus(Collection<PoItem>items){
        boolean allZero = true;
        boolean allFull = true;
        for(PoItem item : items){
            if(item.getReceivedQty()>0){
                allZero = false;
            }
            if(item.getReceivedQty()<item.getOrderedQty()){
                allFull = false;
            }
        }
        if(allFull) return PurchaseOrderStatus.RECEIVED;
        if(allZero) return PurchaseOrderStatus.SENT;
        return PurchaseOrderStatus.PARTIALLY_RECEIVED;
    }
    private Map<Long, PoItem> validateAndMapLines(Long poId, List<GrnLineRequest> lines) {
        Map<Long, PoItem> poItemsById = new HashMap<>();
        for (PoItem item : poItemRepository.findByPoIdOrderByIdAsc(poId)) {
            poItemsById.put(item.getId(), item);
        }

        Set<Long> seenPoItemIds = new HashSet<>();
        for (GrnLineRequest line : lines) {
            if (!seenPoItemIds.add(line.poItemId())) {
                throw new BusinessRuleException("Duplicate poItemId " + line.poItemId() + " in GRN");
            }
            PoItem poItem = poItemsById.get(line.poItemId());
            if (poItem == null) {
                throw new BusinessRuleException("PO item " + line.poItemId() + " does not belong to purchase order " + poId);
            }
            if (line.receivedQty() != line.acceptedQty() + line.damagedQty()) {
                throw new BusinessRuleException(
                        "GRN line invariant violated for poItemId " + line.poItemId()
                                + ": receivedQty must equal acceptedQty + damagedQty");
            }
            int remaining = poItem.getOrderedQty() - poItem.getReceivedQty();
            if (line.acceptedQty() > remaining) {
                throw new BusinessRuleException(
                        "Over-receipt rejected for poItemId " + line.poItemId()
                                + ": acceptedQty=" + line.acceptedQty() + ", remaining=" + remaining);
            }
        }
        return poItemsById;
    }

    private List<GrnLine> saveLines(Long grnId, List<GrnLineRequest> lines, Map<Long, PoItem> poItemsById) {
        List<GrnLine> entities = lines.stream()
                .map(l -> {
                    PoItem poItem = poItemsById.get(l.poItemId());
                    return new GrnLine(grnId, l.poItemId(), poItem.getProductId(),
                            l.receivedQty(), l.acceptedQty(), l.damagedQty());
                })
                .toList();
        return grnLineRepository.saveAll(entities);
    }

    private Map<Long, List<DamageReport>> loadReportsByLine(List<GrnLine> lines) {
        if (lines.isEmpty()) {
            return Map.of();
        }
        List<Long> lineIds = lines.stream().map(GrnLine::getId).toList();
        Map<Long, List<DamageReport>> map = new HashMap<>();
        for (DamageReport report : damageReportRepository.findByGrnLineIdInOrderByIdAsc(lineIds)) {
            map.computeIfAbsent(report.getGrnLineId(), k -> new ArrayList<>()).add(report);
        }
        return map;
    }
}
