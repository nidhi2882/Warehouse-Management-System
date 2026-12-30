package com.storesync.order;

import com.storesync.common.api.ApiResponse;
import com.storesync.common.api.PagedResponse;
import com.storesync.common.security.UserPrincipal;
import com.storesync.order.dto.ShipmentResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/shipments")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('OWNER','SALES_MANAGER','WAREHOUSE_MANAGER')")
public class ShipmentController {

    private final ShipmentService shipmentService;

    @GetMapping
    public ApiResponse<PagedResponse<ShipmentResponse>> list(
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) Long orderId,
            @RequestParam(required = false) ShipmentStatus status,
            @RequestParam(defaultValue = "0") Integer page,
            @RequestParam(defaultValue = "20") Integer size,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok(shipmentService.list(warehouseId, orderId, status, page, size, principal.getId()));
    }

    @GetMapping("/{id}")
    public ApiResponse<ShipmentResponse> getById(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok(shipmentService.getById(id, principal.getId()));
    }
}
