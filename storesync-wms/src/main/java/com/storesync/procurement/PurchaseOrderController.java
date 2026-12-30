package com.storesync.procurement;

import com.storesync.common.api.ApiResponse;
import com.storesync.common.api.PagedResponse;
import com.storesync.common.security.UserPrincipal;
import com.storesync.procurement.dto.CancelPoRequest;
import com.storesync.procurement.dto.GrnRequest;
import com.storesync.procurement.dto.GrnResponse;
import com.storesync.procurement.dto.PurchaseOrderRequest;
import com.storesync.procurement.dto.PurchaseOrderResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/purchase-orders")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('OWNER','WAREHOUSE_MANAGER')")
public class PurchaseOrderController {

    private final PurchaseOrderService purchaseOrderService;
    private final GrnService grnService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<PurchaseOrderResponse> create(
            @Valid @RequestBody PurchaseOrderRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("Purchase order created", purchaseOrderService.create(request, principal.getId()));
    }

    @PutMapping("/{id}")
    public ApiResponse<PurchaseOrderResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody PurchaseOrderRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("Purchase order updated", purchaseOrderService.update(id, request, principal.getId()));
    }

    @GetMapping
    public ApiResponse<PagedResponse<PurchaseOrderResponse>> list(
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) PurchaseOrderStatus status,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(defaultValue = "0") Integer page,
            @RequestParam(defaultValue = "20") Integer size,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok(purchaseOrderService.list(warehouseId, status, supplierId, page, size, principal.getId()));
    }

    @GetMapping("/{id}")
    public ApiResponse<PurchaseOrderResponse> getById(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok(purchaseOrderService.getById(id, principal.getId()));
    }

    @PostMapping("/{id}/send")
    public ApiResponse<PurchaseOrderResponse> send(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("Purchase order sent", purchaseOrderService.send(id, principal.getId()));
    }

    @PostMapping("/{id}/close")
    public ApiResponse<PurchaseOrderResponse> close(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("Purchase order closed", purchaseOrderService.close(id, principal.getId()));
    }

    @PostMapping("/{id}/cancel")
    public ApiResponse<PurchaseOrderResponse> cancel(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) CancelPoRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        String reason = (request != null) ? request.reason() : null;
        return ApiResponse.ok("Purchase order cancelled", purchaseOrderService.cancel(id, reason, principal.getId()));
    }

    @PostMapping("/{id}/grns")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<GrnResponse> createGrn(
            @PathVariable Long id,
            @Valid @RequestBody GrnRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("GRN created", grnService.create(id, request, principal.getId()));
    }
}
