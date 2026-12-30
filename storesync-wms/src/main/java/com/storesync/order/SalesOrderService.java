package com.storesync.order;

import com.storesync.common.api.PagedResponse;
import com.storesync.order.dto.OverrideAllocationsRequest;
import com.storesync.order.dto.SalesOrderRequest;
import com.storesync.order.dto.SalesOrderResponse;

public interface SalesOrderService {

    SalesOrderResponse create(SalesOrderRequest request, Long actorUserId);

    SalesOrderResponse update(Long orderId, SalesOrderRequest request, Long actorUserId);

    PagedResponse<SalesOrderResponse> list(
            SalesOrderStatus status,
            Long customerId,
            Long originWarehouseId,
            Integer page,
            Integer size,
            Long actorUserId
    );

    SalesOrderResponse getById(Long orderId, Long actorUserId);

    // ---- Hand-written complex outbound methods (TODO: implement before wiring routes) ----

    SalesOrderResponse allocate(Long orderId, Long actorUserId);

    SalesOrderResponse overrideAllocations(Long orderId, OverrideAllocationsRequest request, Long actorUserId);

    SalesOrderResponse approve(Long orderId, Long actorUserId);

    SalesOrderResponse readyToShip(Long orderId, Long actorUserId);

    SalesOrderResponse cancel(Long orderId, String reason, Long actorUserId);
}
