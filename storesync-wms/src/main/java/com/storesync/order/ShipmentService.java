package com.storesync.order;

import com.storesync.common.api.PagedResponse;
import com.storesync.order.dto.ShipmentResponse;

public interface ShipmentService {

    PagedResponse<ShipmentResponse> list(
            Long warehouseId,
            Long orderId,
            ShipmentStatus status,
            Integer page,
            Integer size,
            Long actorUserId
    );

    ShipmentResponse getById(Long shipmentId, Long actorUserId);

    // ---- Hand-written handover method (TODO: implement before wiring POST /handover) ----

    ShipmentResponse handover(Long shipmentId, String carrierName, String trackingNumber, Long actorUserId);
}
