package com.storesync.product;

import com.storesync.common.api.ActiveStatusRequest;
import com.storesync.common.api.ApiResponse;
import com.storesync.common.security.UserPrincipal;
import com.storesync.product.dto.ReplaceSupplierProductsRequest;
import com.storesync.product.dto.SupplierProductResponse;
import com.storesync.product.dto.SupplierRequest;
import com.storesync.product.dto.SupplierResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/suppliers")
@RequiredArgsConstructor
public class SupplierController {

    private final SupplierService supplierService;

    @GetMapping
    @PreAuthorize("hasAnyRole('OWNER','WAREHOUSE_MANAGER')")
    public ApiResponse<List<SupplierResponse>> list(@RequestParam(defaultValue = "false") boolean activeOnly) {
        return ApiResponse.ok(supplierService.list(activeOnly));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('OWNER','WAREHOUSE_MANAGER')")
    public ApiResponse<SupplierResponse> getById(@PathVariable Long id) {
        return ApiResponse.ok(supplierService.getById(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER','WAREHOUSE_MANAGER')")
    public ApiResponse<SupplierResponse> create(
            @Valid @RequestBody SupplierRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("Supplier created", supplierService.create(request, principal.getId()));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('OWNER','WAREHOUSE_MANAGER')")
    public ApiResponse<SupplierResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody SupplierRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("Supplier updated", supplierService.update(id, request, principal.getId()));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('OWNER','WAREHOUSE_MANAGER')")
    public ApiResponse<SupplierResponse> setStatus(
            @PathVariable Long id,
            @Valid @RequestBody ActiveStatusRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("Supplier status updated",
                supplierService.setActive(id, request.active(), principal.getId()));
    }

    @GetMapping("/{id}/products")
    @PreAuthorize("hasAnyRole('OWNER','WAREHOUSE_MANAGER')")
    public ApiResponse<List<SupplierProductResponse>> listProducts(@PathVariable Long id) {
        return ApiResponse.ok(supplierService.listProducts(id));
    }

    @PutMapping("/{id}/products")
    @PreAuthorize("hasAnyRole('OWNER','WAREHOUSE_MANAGER')")
    public ApiResponse<List<SupplierProductResponse>> replaceProducts(
            @PathVariable Long id,
            @Valid @RequestBody ReplaceSupplierProductsRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("Supplier products updated",
                supplierService.replaceProducts(id, request.items(), principal.getId()));
    }
}
