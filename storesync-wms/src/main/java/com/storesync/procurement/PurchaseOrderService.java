package com.storesync.procurement;

import com.storesync.common.api.PagedResponse;
import com.storesync.procurement.dto.PurchaseOrderRequest;
import com.storesync.procurement.dto.PurchaseOrderResponse;

public interface PurchaseOrderService {

    PurchaseOrderResponse create(PurchaseOrderRequest request, Long actorUserId);

    PurchaseOrderResponse update(Long poId, PurchaseOrderRequest request, Long actorUserId);

    PagedResponse<PurchaseOrderResponse> list(
            Long warehouseId,
            PurchaseOrderStatus status,
            Long supplierId,
            Integer page,
            Integer size,
            Long actorUserId
    );

    PurchaseOrderResponse getById(Long poId, Long actorUserId);

    // ---- Hand-written state-transition methods (TODO: implement before wiring POST routes) ----

    PurchaseOrderResponse send(Long poId, Long actorUserId);

    PurchaseOrderResponse close(Long poId, Long actorUserId);

    PurchaseOrderResponse cancel(Long poId, String reason, Long actorUserId);
}
