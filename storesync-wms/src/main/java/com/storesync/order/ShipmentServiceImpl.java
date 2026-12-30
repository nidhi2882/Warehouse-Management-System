package com.storesync.order;

import com.storesync.common.api.PagedResponse;
import com.storesync.common.api.PaginationUtils;
import com.storesync.common.exception.ResourceNotFoundException;
import com.storesync.order.dto.ShipmentResponse;
import com.storesync.user.UserAccessService;
import com.storesync.warehouse.WarehouseScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ShipmentServiceImpl implements ShipmentService {

    private final ShipmentRepository shipmentRepository;
    private final SalesOrderRepository salesOrderRepository;
    private final WarehouseScopeService warehouseScopeService;
    private final UserAccessService userAccessService;

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<ShipmentResponse> list(
            Long warehouseId,
            Long orderId,
            ShipmentStatus status,
            Integer page,
            Integer size,
            Long actorUserId
    ) {
        Pageable pageable = PaginationUtils.toPageable(page, size);
        Page<Shipment> result;

        if (warehouseId != null) {
            warehouseScopeService.assertAccess(actorUserId, warehouseId);
            result = shipmentRepository.search(null, warehouseId, orderId, status, pageable);
        } else if (userAccessService.isOwner(actorUserId)) {
            result = shipmentRepository.search(null, null, orderId, status, pageable);
        } else {
            Set<Long> allowedWarehouses = userAccessService.getAssignedWarehouseIds(actorUserId);
            if (allowedWarehouses.isEmpty()) {
                return new PagedResponse<>(List.of(), pageable.getPageNumber(), pageable.getPageSize(), 0, 0);
            }
            result = shipmentRepository.search(allowedWarehouses, null, orderId, status, pageable);
        }
        return PagedResponse.from(result.map(ShipmentResponse::from));
    }

    @Override
    @Transactional(readOnly = true)
    public ShipmentResponse getById(Long shipmentId, Long actorUserId) {
        Shipment shipment = shipmentRepository.findById(shipmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Shipment", shipmentId));

        if (!userAccessService.isOwner(actorUserId)) {
            Set<Long> allowedWarehouses = userAccessService.getAssignedWarehouseIds(actorUserId);
            boolean canSeeShipment = allowedWarehouses.contains(shipment.getWarehouseId());
            if (!canSeeShipment) {
                SalesOrder order = salesOrderRepository.findById(shipment.getSalesOrderId()).orElse(null);
                canSeeShipment = order != null && allowedWarehouses.contains(order.getOriginWarehouseId());
            }
            if (!canSeeShipment) {
                throw new AccessDeniedException("You do not have access to shipment " + shipmentId);
            }
        }
        return ShipmentResponse.from(shipment);
    }

    // ---- TODO: hand-written handover method ----

    @Override
    public ShipmentResponse handover(Long shipmentId, String carrierName, String trackingNumber, Long actorUserId) {
        throw new UnsupportedOperationException("TODO: implement ShipmentService.handover");
    }
}
