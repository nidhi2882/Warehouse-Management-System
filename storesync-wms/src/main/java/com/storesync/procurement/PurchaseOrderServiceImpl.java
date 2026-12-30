package com.storesync.procurement;

import com.storesync.common.api.PagedResponse;
import com.storesync.common.api.PaginationUtils;
import com.storesync.common.audit.AuditService;
import com.storesync.common.exception.BusinessRuleException;
import com.storesync.common.exception.InvalidStateException;
import com.storesync.common.exception.ResourceNotFoundException;
import com.storesync.common.util.TextUtils;
import com.storesync.procurement.dto.PurchaseOrderRequest;
import com.storesync.procurement.dto.PurchaseOrderRequest.PoItemRequest;
import com.storesync.procurement.dto.PurchaseOrderResponse;
import com.storesync.product.ProductService;
import com.storesync.product.SupplierService;
import com.storesync.product.dto.SupplierResponse;
import com.storesync.user.UserAccessService;
import com.storesync.warehouse.WarehouseScopeService;
import com.storesync.warehouse.WarehouseService;
import com.storesync.warehouse.dto.WarehouseResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class PurchaseOrderServiceImpl implements PurchaseOrderService {

    private final PurchaseOrderRepository purchaseOrderRepository;
    private final PoItemRepository poItemRepository;
    private final GrnRepository grnRepository;
    private final SupplierService supplierService;
    private final ProductService productService;
    private final WarehouseService warehouseService;
    private final WarehouseScopeService warehouseScopeService;
    private final UserAccessService userAccessService;
    private final AuditService auditService;

    @Override
    @Transactional
    public PurchaseOrderResponse create(PurchaseOrderRequest request, Long actorUserId) {
        warehouseScopeService.assertAccess(actorUserId, request.warehouseId());
        warehouseService.assertWarehouseExists(request.warehouseId());

        SupplierResponse supplier = supplierService.getById(request.supplierId());
        if (!supplier.active()) {
            throw new BusinessRuleException("Supplier '" + supplier.companyName() + "' is inactive");
        }
        validateItems(request.items());

        String poNumber = "PO-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        PurchaseOrder po = new PurchaseOrder(
                poNumber,
                request.supplierId(),
                request.warehouseId(),
                request.expectedDate(),
                actorUserId
        );
        PurchaseOrder saved = purchaseOrderRepository.save(po);

        List<PoItem> items = saveItems(saved.getId(), request.items());
        auditService.log(actorUserId, "CREATE_PO", "PURCHASE_ORDER", saved.getId(), saved.getWarehouseId(),
                "Created PO " + saved.getPoNumber() + " items=" + items.size());
        log.info("Created PO id={}, poNumber={}, warehouseId={}", saved.getId(), saved.getPoNumber(), saved.getWarehouseId());
        return PurchaseOrderResponse.from(saved, items, List.of());
    }

    @Override
    @Transactional
    public PurchaseOrderResponse update(Long poId, PurchaseOrderRequest request, Long actorUserId) {
        PurchaseOrder po = purchaseOrderRepository.findForUpdateById(poId)
                .orElseThrow(() -> new ResourceNotFoundException("PurchaseOrder", poId));
        warehouseScopeService.assertAccess(actorUserId, po.getWarehouseId());

        if (po.getStatus() != PurchaseOrderStatus.DRAFT) {
            throw new InvalidStateException("Only DRAFT purchase orders can be edited (current status: " + po.getStatus() + ")");
        }
        if (!po.getWarehouseId().equals(request.warehouseId())) {
            warehouseScopeService.assertAccess(actorUserId, request.warehouseId());
            warehouseService.assertWarehouseExists(request.warehouseId());
            po.setWarehouseId(request.warehouseId());
        }

        SupplierResponse supplier = supplierService.getById(request.supplierId());
        if (!supplier.active()) {
            throw new BusinessRuleException("Supplier '" + supplier.companyName() + "' is inactive");
        }
        validateItems(request.items());

        po.setSupplierId(request.supplierId());
        po.setExpectedDate(request.expectedDate());
        PurchaseOrder saved = purchaseOrderRepository.save(po);

        poItemRepository.deleteByPoId(saved.getId());
        poItemRepository.flush();
        List<PoItem> items = saveItems(saved.getId(), request.items());

        auditService.log(actorUserId, "UPDATE_PO", "PURCHASE_ORDER", saved.getId(), saved.getWarehouseId(),
                "Updated PO " + saved.getPoNumber() + " items=" + items.size());
        return PurchaseOrderResponse.from(saved, items, List.of());
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<PurchaseOrderResponse> list(
            Long warehouseId,
            PurchaseOrderStatus status,
            Long supplierId,
            Integer page,
            Integer size,
            Long actorUserId
    ) {
        Pageable pageable = PaginationUtils.toPageable(page, size);
        Page<PurchaseOrder> result;

        if (warehouseId != null) {
            warehouseScopeService.assertAccess(actorUserId, warehouseId);
            result = purchaseOrderRepository.search(null, warehouseId, status, supplierId, pageable);
        } else if (userAccessService.isOwner(actorUserId)) {
            result = purchaseOrderRepository.search(null, null, status, supplierId, pageable);
        } else {
            Set<Long> allowedWarehouses = userAccessService.getAssignedWarehouseIds(actorUserId);
            if (allowedWarehouses.isEmpty()) {
                return new PagedResponse<>(List.of(), pageable.getPageNumber(), pageable.getPageSize(), 0, 0);
            }
            result = purchaseOrderRepository.search(allowedWarehouses, null, status, supplierId, pageable);
        }

        Page<PurchaseOrderResponse> mapped = result.map(po ->
                PurchaseOrderResponse.from(po, poItemRepository.findByPoIdOrderByIdAsc(po.getId()), List.of()));
        return PagedResponse.from(mapped);
    }

    @Override
    @Transactional(readOnly = true)
    public PurchaseOrderResponse getById(Long poId, Long actorUserId) {
        PurchaseOrder po = purchaseOrderRepository.findById(poId)
                .orElseThrow(() -> new ResourceNotFoundException("PurchaseOrder", poId));
        warehouseScopeService.assertAccess(actorUserId, po.getWarehouseId());
        List<PoItem> items = poItemRepository.findByPoIdOrderByIdAsc(po.getId());
        List<Grn> grns = grnRepository.findByPoIdOrderByCreatedAtDescIdDesc(po.getId());
        return PurchaseOrderResponse.from(po, items, grns);
    }

    // ---- TODO: hand-written PO state-transition methods ----

    @Override
    @Transactional
    public PurchaseOrderResponse send(Long poId, Long actorUserId) {
        //check PO
        PurchaseOrder po = purchaseOrderRepository.findForUpdateById(poId).orElseThrow(()->new ResourceNotFoundException("PurchaseOrder",poId));
        warehouseScopeService.assertAccess(actorUserId,po.getWarehouseId());
        //if sent then reject
        if(po.getStatus()==PurchaseOrderStatus.SENT){
            throw new InvalidStateException("Sent order cannot be sent again");
        }
        po.getStatus().assertCanMoveTo(PurchaseOrderStatus.SENT);
        //supplier active or not
        if (!supplierService.getById(po.getSupplierId()).active()) {
            throw new BusinessRuleException("Supplier is inactive");
        }
        //warehouse active or not
        WarehouseResponse wh = warehouseService.findByIds(List.of(po.getWarehouseId())).get(po.getWarehouseId());
        if(wh == null || !wh.active()){
            throw new BusinessRuleException("Warehouse is inactive");
        }
        //atleast one item present
        List<PoItem> items = poItemRepository.findByPoIdOrderByIdAsc(po.getId());
        if (items.isEmpty()) {
            throw new BusinessRuleException("Purchase order must have at least one item");
        }
        po.setStatus(PurchaseOrderStatus.SENT);
        PurchaseOrder saved = purchaseOrderRepository.save(po);
        List<Grn> grns = grnRepository.findByPoIdOrderByCreatedAtDescIdDesc(saved.getId());
        auditService.log(actorUserId, "SEND_PO", "PURCHASE_ORDER", saved.getId(), saved.getWarehouseId(),
                "Sent PO " + saved.getPoNumber());
        return PurchaseOrderResponse.from(saved, items, grns);
    }

    @Override
    @Transactional
    public PurchaseOrderResponse close(Long poId, Long actorUserId) {
        //check PO
        PurchaseOrder po = purchaseOrderRepository.findForUpdateById(poId).orElseThrow(()->new ResourceNotFoundException("PurchaseOrder",poId));
        warehouseScopeService.assertAccess(actorUserId,po.getWarehouseId());
        //if sent then reject
        if(po.getStatus()==PurchaseOrderStatus.CLOSED){
            throw new InvalidStateException("Closed order cannot be closed again");
        }
        po.getStatus().assertCanMoveTo(PurchaseOrderStatus.CLOSED);
        po.setStatus(PurchaseOrderStatus.CLOSED);
        PurchaseOrder saved = purchaseOrderRepository.save(po);
        List<PoItem> items = poItemRepository.findByPoIdOrderByIdAsc(saved.getId());
        List<Grn> grns = grnRepository.findByPoIdOrderByCreatedAtDescIdDesc(saved.getId());
        //audit
        auditService.log(actorUserId, "CLOSE_PO", "PURCHASE_ORDER", saved.getId(), saved.getWarehouseId(),
                "Closed PO " + saved.getPoNumber());
        return PurchaseOrderResponse.from(saved,items,grns);
    }

    @Override
    @Transactional
    public PurchaseOrderResponse cancel(Long poId, String reason, Long actorUserId) {
        //check PO
        PurchaseOrder po = purchaseOrderRepository.findForUpdateById(poId).orElseThrow(()->new ResourceNotFoundException("PurchaseOrder",poId));
        warehouseScopeService.assertAccess(actorUserId,po.getWarehouseId());
        //if cancelled then cannot be cancelled
        if(po.getStatus()==PurchaseOrderStatus.CANCELLED){
            throw new InvalidStateException("Cancelled Ordered cannot be cancelled again");
        };
        po.getStatus().assertCanMoveTo(PurchaseOrderStatus.CANCELLED);
        if (grnRepository.existsByPoIdAndStatus(poId, GrnStatus.CONFIRMED)) {
            throw new BusinessRuleException("Cannot cancel PO with confirmed GRNs");
        }
        List<Grn> grns = grnRepository.findByPoIdOrderByCreatedAtDescIdDesc(poId);
        for (Grn grn : grns) {
            if (grn.getStatus() == GrnStatus.DRAFT) {  // fixed getSatus typo
                grn.getStatus().assertCanMoveTo(GrnStatus.CANCELLED);
                grn.setStatus(GrnStatus.CANCELLED);
                grnRepository.save(grn);
            }
        }
        po.setStatus(PurchaseOrderStatus.CANCELLED);
        //load the items
        List<PoItem> items = poItemRepository.findByPoIdOrderByIdAsc(po.getId());
        PurchaseOrder saved = purchaseOrderRepository.save(po);
        String trimmedReason = TextUtils.trimToNull(reason);
        auditService.log(actorUserId, "CANCEL_PO", "PURCHASE_ORDER", saved.getId(), saved.getWarehouseId(),
                "Cancelled PO " + saved.getPoNumber() + (trimmedReason != null ? ": " + trimmedReason : ""));
        return PurchaseOrderResponse.from(saved,items,grns);
    }

    private void validateItems(List<PoItemRequest> items) {
        Set<Long> seenProducts = new HashSet<>();
        for (PoItemRequest item : items) {
            if (!seenProducts.add(item.productId())) {
                throw new BusinessRuleException("Duplicate productId " + item.productId() + " in purchase order");
            }
            productService.assertProductExists(item.productId());
        }
    }

    private List<PoItem> saveItems(Long poId, List<PoItemRequest> requests) {
        List<PoItem> entities = requests.stream()
                .map(r -> new PoItem(poId, r.productId(), r.orderedQty(), r.unitCost()))
                .toList();
        return poItemRepository.saveAll(entities);
    }
}
