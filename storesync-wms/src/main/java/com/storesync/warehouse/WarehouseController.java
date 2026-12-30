package com.storesync.warehouse;

import com.storesync.common.api.ActiveStatusRequest;
import com.storesync.common.api.ApiResponse;
import com.storesync.common.api.PagedResponse;
import com.storesync.common.security.UserPrincipal;
import com.storesync.user.UserService;
import com.storesync.user.dto.UserResponse;
import com.storesync.warehouse.dto.StorageLocationRequest;
import com.storesync.warehouse.dto.StorageLocationResponse;
import com.storesync.warehouse.dto.WarehouseRequest;
import com.storesync.warehouse.dto.WarehouseResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/warehouses")
@RequiredArgsConstructor
public class WarehouseController {

    private final WarehouseService warehouseService;
    private final StorageLocationService storageLocationService;
    private final UserService userService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('OWNER')")
    public ApiResponse<WarehouseResponse> create(
            @Valid @RequestBody WarehouseRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("Warehouse created", warehouseService.create(request, principal.getId()));
    }

    @GetMapping
    public ApiResponse<List<WarehouseResponse>> list(
            @RequestParam(defaultValue = "false") boolean activeOnly,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok(warehouseService.listForUser(principal.getId(), activeOnly));
    }

    @GetMapping("/{id}")
    public ApiResponse<WarehouseResponse> getById(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok(warehouseService.getById(id, principal.getId()));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('OWNER')")
    public ApiResponse<WarehouseResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody WarehouseRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("Warehouse updated", warehouseService.update(id, request, principal.getId()));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('OWNER')")
    public ApiResponse<WarehouseResponse> setStatus(
            @PathVariable Long id,
            @Valid @RequestBody ActiveStatusRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("Warehouse status updated",
                warehouseService.setActive(id, request.active(), principal.getId()));
    }

    @GetMapping("/{id}/workers")
    @PreAuthorize("hasAnyRole('OWNER','WAREHOUSE_MANAGER','SALES_MANAGER')")
    public ApiResponse<PagedResponse<UserResponse>> listWorkers(
            @PathVariable Long id,
            @RequestParam(defaultValue = "0") Integer page,
            @RequestParam(defaultValue = "20") Integer size,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok(userService.listWorkersForWarehouse(id, page, size, principal.getId()));
    }

    @GetMapping("/{id}/locations")
    public ApiResponse<List<StorageLocationResponse>> listLocations(
            @PathVariable Long id,
            @RequestParam(required = false) LocationType type,
            @RequestParam(defaultValue = "false") boolean activeOnly,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok(storageLocationService.listByWarehouse(id, type, activeOnly, principal.getId()));
    }

    @PostMapping("/{id}/locations")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER','WAREHOUSE_MANAGER')")
    public ApiResponse<StorageLocationResponse> createLocation(
            @PathVariable Long id,
            @Valid @RequestBody StorageLocationRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("Storage location created",
                storageLocationService.createStorageBin(id, request, principal.getId()));
    }
}
