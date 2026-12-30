package com.storesync.product;

import com.storesync.product.dto.ReplaceSupplierProductsRequest;
import com.storesync.product.dto.SupplierProductResponse;
import com.storesync.product.dto.SupplierRequest;
import com.storesync.product.dto.SupplierResponse;

import java.util.List;

public interface SupplierService {

    SupplierResponse create(SupplierRequest request, Long actorUserId);

    SupplierResponse update(Long id, SupplierRequest request, Long actorUserId);

    SupplierResponse setActive(Long id, boolean active, Long actorUserId);

    List<SupplierResponse> list(boolean activeOnly);

    SupplierResponse getById(Long id);

    List<SupplierProductResponse> listProducts(Long supplierId);

    List<SupplierProductResponse> replaceProducts(
            Long supplierId,
            List<ReplaceSupplierProductsRequest.SupplierProductItem> items,
            Long actorUserId
    );
}
