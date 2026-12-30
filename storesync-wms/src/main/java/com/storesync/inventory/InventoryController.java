package com.storesync.inventory;

import com.storesync.common.api.ApiResponse;
import com.storesync.common.api.PagedResponse;
import com.storesync.common.security.UserPrincipal;
import com.storesync.inventory.dto.LowStockItemResponse;
import com.storesync.inventory.dto.StockAdjustmentRequest;
import com.storesync.inventory.dto.StockItemResponse;
import com.storesync.inventory.dto.StockMovementResponse;
import com.storesync.inventory.dto.WarehouseStockSummaryResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class InventoryController {

    private final InventoryService inventoryService;

    @GetMapping("/warehouses/{wid}/stock")
    @PreAuthorize("hasAnyRole('OWNER','WAREHOUSE_MANAGER','SALES_MANAGER')")
    public ApiResponse<PagedResponse<StockItemResponse>> getWarehouseStock(
            @PathVariable("wid") Long warehouseId,
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) Long locationId,
            @RequestParam(defaultValue = "0") Integer page,
            @RequestParam(defaultValue = "20") Integer size,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok(inventoryService.getWarehouseStock(
                warehouseId, productId, locationId, page, size, principal.getId()));
    }

    @GetMapping("/stock/summary")
    @PreAuthorize("hasRole('OWNER')")
    public ApiResponse<PagedResponse<WarehouseStockSummaryResponse>> getStockSummary(
            @RequestParam(required = false) Long productId,
            @RequestParam(defaultValue = "0") Integer page,
            @RequestParam(defaultValue = "20") Integer size
    ) {
        return ApiResponse.ok(inventoryService.getStockSummary(productId, page, size));
    }

    @GetMapping("/warehouses/{wid}/stock/low")
    @PreAuthorize("hasAnyRole('OWNER','WAREHOUSE_MANAGER')")
    public ApiResponse<PagedResponse<LowStockItemResponse>> getLowStock(
            @PathVariable("wid") Long warehouseId,
            @RequestParam(defaultValue = "0") Integer page,
            @RequestParam(defaultValue = "20") Integer size,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok(inventoryService.getLowStock(warehouseId, page, size, principal.getId()));
    }

    @GetMapping("/products/{id}/movements")
    @PreAuthorize("hasAnyRole('OWNER','WAREHOUSE_MANAGER','SALES_MANAGER')")
    public ApiResponse<PagedResponse<StockMovementResponse>> getProductMovements(
            @PathVariable("id") Long productId,
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(defaultValue = "0") Integer page,
            @RequestParam(defaultValue = "20") Integer size,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok(inventoryService.getProductMovements(
                productId, warehouseId, page, size, principal.getId()));
    }

    @PostMapping("/warehouses/{wid}/stock/adjustments")
    @PreAuthorize("hasAnyRole('OWNER','WAREHOUSE_MANAGER')")
    public ApiResponse<StockItemResponse> adjustStock(
            @PathVariable("wid") Long warehouseId,
            @Valid @RequestBody StockAdjustmentRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("Stock adjusted",
                inventoryService.adjust(warehouseId, request, principal.getId()));
    }
}
