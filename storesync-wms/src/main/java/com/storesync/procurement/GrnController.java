package com.storesync.procurement;

import com.storesync.common.api.ApiResponse;
import com.storesync.common.api.PagedResponse;
import com.storesync.common.security.UserPrincipal;
import com.storesync.procurement.dto.DamageReportRequest;
import com.storesync.procurement.dto.DamageReportResponse;
import com.storesync.procurement.dto.GrnRequest;
import com.storesync.procurement.dto.GrnResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('OWNER','WAREHOUSE_MANAGER')")
public class GrnController {

    private final GrnService grnService;

    @PutMapping("/grns/{id}")
    public ApiResponse<GrnResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody GrnRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("GRN updated", grnService.update(id, request, principal.getId()));
    }

    @PostMapping("/grns/{id}/confirm")
    public ApiResponse<GrnResponse> confirm(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("GRN confirmed", grnService.confirm(id, principal.getId()));
    }

    @PostMapping("/grns/{id}/cancel")
    public ApiResponse<GrnResponse> cancel(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("GRN cancelled", grnService.cancel(id, principal.getId()));
    }

    @GetMapping("/grns")
    public ApiResponse<PagedResponse<GrnResponse>> list(
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) Long poId,
            @RequestParam(required = false) GrnStatus status,
            @RequestParam(defaultValue = "0") Integer page,
            @RequestParam(defaultValue = "20") Integer size,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok(grnService.list(warehouseId, poId, status, page, size, principal.getId()));
    }

    @GetMapping("/grns/{id}")
    public ApiResponse<GrnResponse> getById(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok(grnService.getById(id, principal.getId()));
    }

    @PostMapping("/grn-lines/{lineId}/damage-reports")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<DamageReportResponse> addDamageReport(
            @PathVariable Long lineId,
            @Valid @RequestBody DamageReportRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("Damage report added",
                grnService.addDamageReport(lineId, request, principal.getId()));
    }

    @GetMapping("/grn-lines/{lineId}/damage-reports")
    public ApiResponse<List<DamageReportResponse>> listDamageReports(
            @PathVariable Long lineId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok(grnService.listDamageReports(lineId, principal.getId()));
    }
}
