package com.storesync.product;

import com.storesync.product.dto.ProductRequest;
import com.storesync.product.dto.ProductResponse;

import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface ProductService {

    ProductResponse create(ProductRequest request, Long actorUserId);

    ProductResponse update(Long id, ProductRequest request, Long actorUserId);

    ProductResponse setActive(Long id, boolean active, Long actorUserId);

    List<ProductResponse> list(boolean activeOnly);

    ProductResponse getById(Long id);

    void assertProductExists(Long productId);

    Map<Long, ProductResponse> findByIds(Collection<Long> ids);
}
