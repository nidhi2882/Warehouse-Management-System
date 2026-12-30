package com.storesync.warehouse;

import com.storesync.common.api.ActiveStatusRequest;
import com.storesync.common.api.ApiResponse;
import com.storesync.common.security.UserPrincipal;
import com.storesync.warehouse.dto.StorageLocationRequest;
import com.storesync.warehouse.dto.StorageLocationResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/locations")
@RequiredArgsConstructor
public class LocationController {

    private final StorageLocationService storageLocationService;

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('OWNER','WAREHOUSE_MANAGER')")
    public ApiResponse<StorageLocationResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody StorageLocationRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("Storage location updated",
                storageLocationService.updateStorageBin(id, request, principal.getId()));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('OWNER','WAREHOUSE_MANAGER')")
    public ApiResponse<StorageLocationResponse> setStatus(
            @PathVariable Long id,
            @Valid @RequestBody ActiveStatusRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("Storage location status updated",
                storageLocationService.setActive(id, request.active(), principal.getId()));
    }
}
