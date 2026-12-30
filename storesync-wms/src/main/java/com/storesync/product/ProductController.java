package com.storesync.product;

import com.storesync.common.api.ActiveStatusRequest;
import com.storesync.common.api.ApiResponse;
import com.storesync.common.security.UserPrincipal;
import com.storesync.product.dto.ProductRequest;
import com.storesync.product.dto.ProductResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductService productService;

    @GetMapping
    @PreAuthorize("hasAnyRole('OWNER','WAREHOUSE_MANAGER','SALES_MANAGER')")
    public ApiResponse<List<ProductResponse>> list(@RequestParam(defaultValue = "false") boolean activeOnly) {
        return ApiResponse.ok(productService.list(activeOnly));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('OWNER','WAREHOUSE_MANAGER','SALES_MANAGER')")
    public ApiResponse<ProductResponse> getById(@PathVariable Long id) {
        return ApiResponse.ok(productService.getById(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OWNER','WAREHOUSE_MANAGER')")
    public ApiResponse<ProductResponse> create(
            @Valid @RequestBody ProductRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("Product created", productService.create(request, principal.getId()));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('OWNER','WAREHOUSE_MANAGER')")
    public ApiResponse<ProductResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody ProductRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("Product updated", productService.update(id, request, principal.getId()));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('OWNER','WAREHOUSE_MANAGER')")
    public ApiResponse<ProductResponse> setStatus(
            @PathVariable Long id,
            @Valid @RequestBody ActiveStatusRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("Product status updated",
                productService.setActive(id, request.active(), principal.getId()));
    }
}
