package com.storesync.order;

import com.storesync.common.api.PagedResponse;
import com.storesync.common.api.PaginationUtils;
import com.storesync.common.audit.AuditService;
import com.storesync.common.exception.BusinessRuleException;
import com.storesync.common.exception.InvalidStateException;
import com.storesync.common.exception.ResourceNotFoundException;
import com.storesync.common.util.TextUtils;
import com.storesync.notification.NotificationService;
import com.storesync.order.dto.OverrideAllocationsRequest;
import com.storesync.order.dto.SalesOrderRequest;
import com.storesync.order.dto.SalesOrderRequest.SalesOrderItemRequest;
import com.storesync.order.dto.SalesOrderResponse;
import com.storesync.product.CustomerService;
import com.storesync.product.ProductService;
import com.storesync.product.dto.CustomerResponse;
import com.storesync.product.dto.ProductResponse;
import com.storesync.user.Role;
import com.storesync.user.UserAccessService;
import com.storesync.warehouse.WarehouseScopeService;
import com.storesync.warehouse.WarehouseService;
import com.storesync.warehouse.dto.WarehouseResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class SalesOrderServiceImpl implements SalesOrderService {

    private final SalesOrderRepository salesOrderRepository;
    private final SalesOrderItemRepository salesOrderItemRepository;
    private final OrderAllocationRepository orderAllocationRepository;
    private final ShipmentRepository shipmentRepository;
    private final CustomerService customerService;
    private final ProductService productService;
    private final WarehouseService warehouseService;
    private final WarehouseScopeService warehouseScopeService;
    private final UserAccessService userAccessService;
    private final NotificationService notificationService;
    private final AuditService auditService;

    @Override
    @Transactional
    public SalesOrderResponse create(SalesOrderRequest request, Long actorUserId) {
        warehouseScopeService.assertAccess(actorUserId, request.originWarehouseId());
        WarehouseResponse origin = warehouseService.findByIds(List.of(request.originWarehouseId()))
                .get(request.originWarehouseId());
        if (origin == null) {
            throw new ResourceNotFoundException("Warehouse", request.originWarehouseId());
        }
        if (!origin.active()) {
            throw new BusinessRuleException("Origin warehouse '" + origin.code() + "' is inactive");
        }

        CustomerResponse customer = customerService.getById(request.customerId());
        Map<Long, ProductResponse> productsById = validateAndLoadProducts(request.items());

        List<LineCalc> calcs = calculateLines(request.items(), productsById);
        BigDecimal totalAmount = calcs.stream()
                .map(LineCalc::lineAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        String shippingAddress = TextUtils.trimToNull(request.shippingAddress());
        if (shippingAddress == null) {
            shippingAddress = TextUtils.trimToNull(customer.shippingAddress());
        }

        String orderNumber = "SO-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        SalesOrder saved = salesOrderRepository.save(new SalesOrder(
                orderNumber,
                request.customerId(),
                request.originWarehouseId(),
                totalAmount,
                shippingAddress,
                actorUserId
        ));

        List<SalesOrderItem> savedItems = saveItems(saved.getId(), calcs);

        notificationService.notifyRoleInWarehouse(
                Role.SALES_MANAGER,
                saved.getOriginWarehouseId(),
                "ORDER_CREATED",
                "New sales order " + saved.getOrderNumber() + " received",
                "SALES_ORDER",
                saved.getId()
        );
        auditService.log(actorUserId, "CREATE_ORDER", "SALES_ORDER", saved.getId(), saved.getOriginWarehouseId(),
                "Created order " + saved.getOrderNumber() + " items=" + savedItems.size() + " total=" + totalAmount);
        log.info("Created sales order id={}, orderNumber={}, originWarehouseId={}",
                saved.getId(), saved.getOrderNumber(), saved.getOriginWarehouseId());
        return SalesOrderResponse.from(saved, savedItems, Map.of(), List.of());
    }

    @Override
    @Transactional
    public SalesOrderResponse update(Long orderId, SalesOrderRequest request, Long actorUserId) {
        SalesOrder order = salesOrderRepository.findForUpdateById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("SalesOrder", orderId));
        warehouseScopeService.assertAccess(actorUserId, order.getOriginWarehouseId());

        if (order.getStatus() != SalesOrderStatus.NEW) {
            throw new InvalidStateException("Only NEW sales orders can be edited (current: " + order.getStatus() + ")");
        }

        if (!order.getOriginWarehouseId().equals(request.originWarehouseId())) {
            warehouseScopeService.assertAccess(actorUserId, request.originWarehouseId());
            WarehouseResponse origin = warehouseService.findByIds(List.of(request.originWarehouseId()))
                    .get(request.originWarehouseId());
            if (origin == null) {
                throw new ResourceNotFoundException("Warehouse", request.originWarehouseId());
            }
            if (!origin.active()) {
                throw new BusinessRuleException("Origin warehouse '" + origin.code() + "' is inactive");
            }
            order.setOriginWarehouseId(request.originWarehouseId());
        }

        CustomerResponse customer = customerService.getById(request.customerId());
        Map<Long, ProductResponse> productsById = validateAndLoadProducts(request.items());
        List<LineCalc> calcs = calculateLines(request.items(), productsById);
        BigDecimal totalAmount = calcs.stream()
                .map(LineCalc::lineAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        String shippingAddress = TextUtils.trimToNull(request.shippingAddress());
        if (shippingAddress == null) {
            shippingAddress = TextUtils.trimToNull(customer.shippingAddress());
        }

        order.setCustomerId(request.customerId());
        order.setShippingAddress(shippingAddress);
        order.setTotalAmount(totalAmount);
        SalesOrder saved = salesOrderRepository.save(order);

        salesOrderItemRepository.deleteByOrderId(saved.getId());
        salesOrderItemRepository.flush();
        List<SalesOrderItem> savedItems = saveItems(saved.getId(), calcs);

        auditService.log(actorUserId, "UPDATE_ORDER", "SALES_ORDER", saved.getId(), saved.getOriginWarehouseId(),
                "Updated order " + saved.getOrderNumber() + " items=" + savedItems.size() + " total=" + totalAmount);
        return SalesOrderResponse.from(saved, savedItems, Map.of(), List.of());
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<SalesOrderResponse> list(
            SalesOrderStatus status,
            Long customerId,
            Long originWarehouseId,
            Integer page,
            Integer size,
            Long actorUserId
    ) {
        Pageable pageable = PaginationUtils.toPageable(page, size);
        Page<SalesOrder> result;

        if (userAccessService.isOwner(actorUserId)) {
            result = salesOrderRepository.searchAll(status, customerId, originWarehouseId, pageable);
        } else {
            if (originWarehouseId != null) {
                warehouseScopeService.assertAccess(actorUserId, originWarehouseId);
            }
            Set<Long> allowedWarehouses = userAccessService.getAssignedWarehouseIds(actorUserId);
            if (allowedWarehouses.isEmpty()) {
                return new PagedResponse<>(List.of(), pageable.getPageNumber(), pageable.getPageSize(), 0, 0);
            }
            result = salesOrderRepository.searchVisible(allowedWarehouses, status, customerId, originWarehouseId, pageable);
        }

        return PagedResponse.from(result.map(this::buildResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public SalesOrderResponse getById(Long orderId, Long actorUserId) {
        SalesOrder order = salesOrderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("SalesOrder", orderId));
        List<SalesOrderItem> items = salesOrderItemRepository.findByOrderIdOrderByIdAsc(order.getId());
        assertOrderVisible(order, items, actorUserId);

        Map<Long, List<OrderAllocation>> allocationsByItem = loadAllocationsByItem(items);
        List<Shipment> shipments = shipmentRepository.findBySalesOrderIdOrderByIdAsc(order.getId());
        return SalesOrderResponse.from(order, items, allocationsByItem, shipments);
    }

    // ---- TODO: hand-written complex outbound methods ----

    @Override
    public SalesOrderResponse allocate(Long orderId, Long actorUserId) {
        //load the order
        SalesOrder order = salesOrderRepository.findById(orderId).orElseThrow(()->new ResourceNotFoundException("SalesOrder",orderId));
        //warehousescope
        warehouseScopeService.assertAccess(actorUserId, order.getOriginWarehouseId());
        //check the statuses allowed
        if(order.getStatus()!=SaleOrderStatus.NEW && order.getStatus()!=SaleOrderStatus.NEEDS_REVIEW && order.getStatus()!=SaleOrderStatus.PROPOSED){
            throw new InvalidStateException("")
        }
        assertOrderVisible(order,item,actorUserId);
        //load the items
        List<SalesOrderItem> items = salesOrderItemRepository.findByOrderId(order.getgetId());
        //delete old propose allocations in case of re-runs
        orderAllocationRepository.deleteByOrderItemIdAndStatus(itemIds,OrderAllocationStatus.PROPOSED);
        orderAllocationRepository.flush();

        //get active warehouse in order's city
        WarehouseResponse origin = warehouseService.findByIds(List.of(order.getOriginWarehouseId()));
        List<Long> sameCityWarehouseIds = warehouseService.findActiveWarehouseIdsInCity(origin.city());

        //for each item check avl stock allocatione engine then save as proposed
        boolean anyManual = false;
        for (SalesOrderItem item : items) {
            Map<Long, Integer> availableByWh = new HashMap<>();
            for (Long whId : sameCityWarehouseIds) {
                availableByWh.put(whId, inventoryService.getAvailableStock(item.getProductId(), whId));
            }

            List<AllocationEngine.Slice> slices =
                    AllocationEngine.allocateLine(order.getOriginWarehouseId(), item.getQuantity(), availableByWh);

            if (slices.isEmpty()) {
                item.getStatus().assertCanMoveTo(SalesOrderItemStatus.NEEDS_MANUAL);
                item.setStatus(SalesOrderItemStatus.NEEDS_MANUAL);
                anyManual = true;
            } else {
                for (AllocationEngine.Slice slice : slices) {
                    orderAllocationRepository.save(new OrderAllocation(
                            item.getId(), slice.warehouseId(), slice.qty(), ProposedBy.SYSTEM));
                }
                item.getStatus().assertCanMoveTo(SalesOrderItemStatus.PROPOSED);
                item.setStatus(SalesOrderItemStatus.PROPOSED);
            }
        }
        salesOrderItemRepository.saveAll(items);

        //update the orderstatus
        SalesOrderStatus nextStatus = anyManual ? SalesOrderStatus.NEEDS_REVIEW : SalesOrderStatus.PROPOSED;
        if (nextStatus != order.getStatus()) {
            order.getStatus().assertCanMoveTo(nextStatus);
            order.setStatus(nextStatus);
        }
        SalesOrder saved = salesOrderRepository.save(order);
        if (anyManual) {
            notificationService.notifyRoleInWarehouse(
                    Role.SALES_MANAGER, saved.getOriginWarehouseId(), "ORDER_NEEDS_REVIEW",
                    "Order " + saved.getOrderNumber() + " has insufficient same-city stock",
                    "SALES_ORDER", saved.getId());
        }
        auditService.log(actorUserId, "ALLOCATE_ORDER", "SALES_ORDER", saved.getId(), saved.getOriginWarehouseId(),
                "Allocated order " + saved.getOrderNumber() + " -> " + saved.getStatus());
        return buildResponse(saved);
    }

    @Override
    @Transactional
    public SalesOrderResponse overrideAllocations(Long orderId, OverrideAllocationsRequest request, Long actorUserId) {
        SalesOrder order = salesOrderRepository.findForUpdateById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("SalesOrder", orderId));
        warehouseScopeService.assertAccess(actorUserId, order.getOriginWarehouseId());

        if (order.getStatus() != SalesOrderStatus.NEW
                && order.getStatus() != SalesOrderStatus.PROPOSED
                && order.getStatus() != SalesOrderStatus.NEEDS_REVIEW) {
            throw new InvalidStateException("Cannot override allocations in status " + order.getStatus());
        }

        List<SalesOrderItem> items = salesOrderItemRepository.findByOrderIdOrderByIdAsc(order.getId());
        Map<Long, SalesOrderItem> itemsById = new HashMap<>();
        List<Long> itemIds = new ArrayList<>();
        for (SalesOrderItem item : items) {
            itemsById.put(item.getId(), item);
            itemIds.add(item.getId());
        }

        Set<Long> targetWarehouseIds = new HashSet<>();
        Set<String> seenPairs = new HashSet<>();
        Map<Long, Integer> sumByItemId = new HashMap<>();
        for (OverrideAllocationsRequest.ItemAllocation entry : request.allocations()) {
            if (!itemsById.containsKey(entry.orderItemId())) {
                throw new BusinessRuleException("Order item " + entry.orderItemId() + " does not belong to order " + order.getId());
            }
            String pairKey = entry.orderItemId() + ":" + entry.warehouseId();
            if (!seenPairs.add(pairKey)) {
                throw new BusinessRuleException("Duplicate allocation for item " + entry.orderItemId()
                        + " and warehouse " + entry.warehouseId());
            }
            targetWarehouseIds.add(entry.warehouseId());
            sumByItemId.merge(entry.orderItemId(), entry.allocatedQty(), Integer::sum);
        }

        Map<Long, WarehouseResponse> warehousesById = warehouseService.findByIds(targetWarehouseIds);
        for (Long whId : targetWarehouseIds) {
            WarehouseResponse wh = warehousesById.get(whId);
            if (wh == null) {
                throw new ResourceNotFoundException("Warehouse", whId);
            }
            if (!wh.active()) {
                throw new BusinessRuleException("Warehouse '" + wh.code() + "' is inactive");
            }
        }

        for (SalesOrderItem item : items) {
            int allocatedTotal = sumByItemId.getOrDefault(item.getId(), 0);
            if (allocatedTotal != item.getQuantity()) {
                throw new BusinessRuleException("Allocated quantity (" + allocatedTotal
                        + ") must equal ordered quantity (" + item.getQuantity() + ") for item " + item.getId());
            }
        }

        orderAllocationRepository.deleteByOrderItemIdInAndStatus(itemIds, OrderAllocationStatus.PROPOSED);
        orderAllocationRepository.flush();

        for (OverrideAllocationsRequest.ItemAllocation entry : request.allocations()) {
            orderAllocationRepository.save(new OrderAllocation(
                    entry.orderItemId(), entry.warehouseId(), entry.allocatedQty(), ProposedBy.MANAGER));
        }

        for (SalesOrderItem item : items) {
            if (item.getStatus() != SalesOrderItemStatus.PROPOSED) {
                item.getStatus().assertCanMoveTo(SalesOrderItemStatus.PROPOSED);
                item.setStatus(SalesOrderItemStatus.PROPOSED);
            }
        }
        salesOrderItemRepository.saveAll(items);

        if (order.getStatus() != SalesOrderStatus.PROPOSED) {
            order.getStatus().assertCanMoveTo(SalesOrderStatus.PROPOSED);
            order.setStatus(SalesOrderStatus.PROPOSED);
        }
        SalesOrder saved = salesOrderRepository.save(order);
        auditService.log(actorUserId, "OVERRIDE_ALLOCATIONS", "SALES_ORDER", saved.getId(), saved.getOriginWarehouseId(),
                "Overrode allocations count=" + request.allocations().size());
        return buildResponse(saved);
    }

    @Override
    public SalesOrderResponse approve(Long orderId, Long actorUserId) {
        throw new UnsupportedOperationException("TODO: implement SalesOrderService.approve");
    }

    @Override
    @Transactional
    public SalesOrderResponse readyToShip(Long orderId, Long actorUserId) {
        //get the order
        SalesOrder order = salesOrderRepository.findForUpdateById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("SalesOrder", orderId));
        warehouseScopeService.assertAccess(actorUserId, order.getOriginWarehouseId());
        if (order.getStatus() == SalesOrderStatus.READY_TO_SHIP) {
            throw new InvalidStateException("Order is already READY_TO_SHIP");
        }
        order.getStatus().assertCanMoveTo(SalesOrderStatus.READY_TO_SHIP);

        List<SalesOrderItem> items = salesOrderItemRepository.findByOrderIdOrderByIdAsc(order.getId());
        List<Long> itemIds = items.stream().map(SalesOrderItem::getId).toList();
        List<OrderAllocation> allocations = itemIds.isEmpty()
                ? List.of()
                : orderAllocationRepository.findByOrderItemIdInOrderByIdAsc(itemIds);

        Set<Long> fulfillingWarehouseIds = new java.util.LinkedHashSet<>();
        for (OrderAllocation alloc : allocations) {
            if (alloc.getStatus() == OrderAllocationStatus.PICKED) {
                fulfillingWarehouseIds.add(alloc.getWarehouseId());
            }
        }
        if (fulfillingWarehouseIds.isEmpty()) {
            throw new BusinessRuleException("No picked allocations found to mark READY_TO_SHIP");
        }

        for (Long whId : fulfillingWarehouseIds) {
            if (!shipmentRepository.existsBySalesOrderIdAndWarehouseId(order.getId(), whId)) {
                shipmentRepository.save(new Shipment(order.getId(), whId, null, null));
                notificationService.notifyRoleInWarehouse(
                        Role.WAREHOUSE_MANAGER,
                        whId,
                        "SHIPMENT_READY",
                        "Order " + order.getOrderNumber() + " is ready to ship from warehouse " + whId,
                        "SALES_ORDER",
                        order.getId()
                );
            }
        }

        order.setStatus(SalesOrderStatus.READY_TO_SHIP);
        SalesOrder saved = salesOrderRepository.save(order);
        auditService.log(actorUserId, "READY_TO_SHIP", "SALES_ORDER", saved.getId(), saved.getOriginWarehouseId(),
                "Created shipments for warehouses=" + fulfillingWarehouseIds);
        return buildResponse(saved);
    }

    @Override
    public SalesOrderResponse cancel(Long orderId, String reason, Long actorUserId) {
        throw new UnsupportedOperationException("TODO: implement SalesOrderService.cancel");
    }
    private SalesOrderResponse buildResponse(SalesOrder order) {
        List<SalesOrderItem> items = salesOrderItemRepository.findByOrderIdOrderByIdAsc(order.getId());
        Map<Long, List<OrderAllocation>> allocationsByItem = loadAllocationsByItem(items);
        List<Shipment> shipments = shipmentRepository.findBySalesOrderIdOrderByIdAsc(order.getId());
        return SalesOrderResponse.from(order, items, allocationsByItem, shipments);
    }

    private void assertOrderVisible(SalesOrder order, List<SalesOrderItem> items, Long actorUserId) {
        if (userAccessService.isOwner(actorUserId)) {
            return;
        }
        Set<Long> allowedWarehouses = userAccessService.getAssignedWarehouseIds(actorUserId);
        if (allowedWarehouses.contains(order.getOriginWarehouseId())) {
            return;
        }
        if (!items.isEmpty()) {
            List<Long> itemIds = items.stream().map(SalesOrderItem::getId).toList();
            if (orderAllocationRepository.existsByOrderItemIdInAndWarehouseIdIn(itemIds, allowedWarehouses)) {
                return;
            }
        }
        throw new AccessDeniedException("You do not have access to sales order " + order.getId());
    }

    private Map<Long, List<OrderAllocation>> loadAllocationsByItem(List<SalesOrderItem> items) {
        if (items.isEmpty()) {
            return Map.of();
        }
        List<Long> itemIds = items.stream().map(SalesOrderItem::getId).toList();
        Map<Long, List<OrderAllocation>> map = new HashMap<>();
        for (OrderAllocation alloc : orderAllocationRepository.findByOrderItemIdInOrderByIdAsc(itemIds)) {
            map.computeIfAbsent(alloc.getOrderItemId(), k -> new ArrayList<>()).add(alloc);
        }
        return map;
    }

    private Map<Long, ProductResponse> validateAndLoadProducts(List<SalesOrderItemRequest> items) {
        Set<Long> seenProducts = new HashSet<>();
        for (SalesOrderItemRequest item : items) {
            if (!seenProducts.add(item.productId())) {
                throw new BusinessRuleException("Duplicate productId " + item.productId() + " in sales order");
            }
        }
        Map<Long, ProductResponse> productsById = productService.findByIds(seenProducts);
        for (Long productId : seenProducts) {
            ProductResponse product = productsById.get(productId);
            if (product == null) {
                throw new ResourceNotFoundException("Product", productId);
            }
            if (!product.active()) {
                throw new BusinessRuleException("Product '" + product.sku() + "' is inactive");
            }
        }
        return productsById;
    }

    private List<LineCalc> calculateLines(
            List<SalesOrderItemRequest> requests,
            Map<Long, ProductResponse> productsById
    ) {
        List<LineCalc> result = new ArrayList<>();
        for (SalesOrderItemRequest req : requests) {
            ProductResponse product = productsById.get(req.productId());
            BigDecimal unitPrice = (req.unitPrice() != null) ? req.unitPrice() : product.unitPrice();
            if (unitPrice == null) {
                throw new BusinessRuleException("Unit price is required for product '" + product.sku() + "'");
            }
            BigDecimal lineAmount = unitPrice.multiply(BigDecimal.valueOf(req.quantity()));
            result.add(new LineCalc(req.productId(), req.quantity(), unitPrice, lineAmount));
        }
        return result;
    }

    private List<SalesOrderItem> saveItems(Long orderId, List<LineCalc> calcs) {
        List<SalesOrderItem> entities = calcs.stream()
                .map(c -> new SalesOrderItem(orderId, c.productId(), c.quantity(), c.unitPrice(), c.lineAmount()))
                .toList();
        return salesOrderItemRepository.saveAll(entities);
    }

    private record LineCalc(Long productId, int quantity, BigDecimal unitPrice, BigDecimal lineAmount) {
    }
}
