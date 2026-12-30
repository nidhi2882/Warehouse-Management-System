package com.storesync.product;

import com.storesync.common.api.ApiResponse;
import com.storesync.common.security.UserPrincipal;
import com.storesync.product.dto.ReorderLevelRequest;
import com.storesync.product.dto.ReorderLevelResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/warehouses/{warehouseId}/reorder-levels")
@RequiredArgsConstructor
public class ReorderLevelController {

    private final ReorderLevelService reorderLevelService;

    @GetMapping
    @PreAuthorize("hasAnyRole('OWNER','WAREHOUSE_MANAGER','SALES_MANAGER')")
    public ApiResponse<List<ReorderLevelResponse>> list(
            @PathVariable Long warehouseId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok(reorderLevelService.listByWarehouse(warehouseId, principal.getId()));
    }

    @PutMapping("/{productId}")
    @PreAuthorize("hasAnyRole('OWNER','WAREHOUSE_MANAGER')")
    public ApiResponse<ReorderLevelResponse> upsert(
            @PathVariable Long warehouseId,
            @PathVariable Long productId,
            @Valid @RequestBody ReorderLevelRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("Reorder level updated",
                reorderLevelService.upsert(warehouseId, productId, request.level(), principal.getId()));
    }
}
