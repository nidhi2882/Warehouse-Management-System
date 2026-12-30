package com.storesync.order;

import com.storesync.common.api.ApiResponse;
import com.storesync.common.api.PagedResponse;
import com.storesync.common.security.UserPrincipal;
import com.storesync.order.dto.SalesOrderRequest;
import com.storesync.order.dto.SalesOrderResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/sales-orders")
@RequiredArgsConstructor
public class SalesOrderController {

    private final SalesOrderService salesOrderService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER','SALES_MANAGER')")
    public ApiResponse<SalesOrderResponse> create(
            @Valid @RequestBody SalesOrderRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("Sales order created", salesOrderService.create(request, principal.getId()));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('OWNER','SALES_MANAGER')")
    public ApiResponse<SalesOrderResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody SalesOrderRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("Sales order updated", salesOrderService.update(id, request, principal.getId()));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('OWNER','SALES_MANAGER','WAREHOUSE_MANAGER')")
    public ApiResponse<PagedResponse<SalesOrderResponse>> list(
            @RequestParam(required = false) SalesOrderStatus status,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) Long originWarehouseId,
            @RequestParam(defaultValue = "0") Integer page,
            @RequestParam(defaultValue = "20") Integer size,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok(salesOrderService.list(status, customerId, originWarehouseId, page, size, principal.getId()));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('OWNER','SALES_MANAGER','WAREHOUSE_MANAGER')")
    public ApiResponse<SalesOrderResponse> getById(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok(salesOrderService.getById(id, principal.getId()));
    }
}
