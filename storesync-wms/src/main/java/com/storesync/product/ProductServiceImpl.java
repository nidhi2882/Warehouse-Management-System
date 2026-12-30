package com.storesync.product;

import com.storesync.common.audit.AuditService;
import com.storesync.common.exception.DataConflictException;
import com.storesync.common.exception.ResourceNotFoundException;
import com.storesync.common.util.TextUtils;
import com.storesync.product.dto.ProductRequest;
import com.storesync.product.dto.ProductResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProductServiceImpl implements ProductService {

    private final ProductRepository productRepository;
    private final AuditService auditService;

    @Override
    @Transactional
    public ProductResponse create(ProductRequest request, Long actorUserId) {
        String sku = request.sku().trim().toUpperCase();
        if (productRepository.existsBySkuIgnoreCase(sku)) {
            throw new DataConflictException("Product SKU '" + sku + "' already exists");
        }

        String uom = (request.uom() == null || request.uom().isBlank()) ? "PCS" : request.uom().trim().toUpperCase();
        Product product = new Product(
                sku,
                request.name().trim(),
                TextUtils.trimToNull(request.category()),
                uom,
                request.unitPrice(),
                request.costPrice()
        );
        Product saved = productRepository.save(product);
        auditService.log(actorUserId, "CREATE_PRODUCT", "PRODUCT", saved.getId(),
                "Created product " + saved.getSku());
        log.info("Created product id={}, sku={}", saved.getId(), saved.getSku());
        return ProductResponse.from(saved);
    }

    @Override
    @Transactional
    public ProductResponse update(Long id, ProductRequest request, Long actorUserId) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product", id));

        String sku = request.sku().trim().toUpperCase();
        if (productRepository.existsBySkuIgnoreCaseAndIdNot(sku, id)) {
            throw new DataConflictException("Product SKU '" + sku + "' already exists");
        }

        String uom = (request.uom() == null || request.uom().isBlank()) ? "PCS" : request.uom().trim().toUpperCase();
        product.setSku(sku);
        product.setName(request.name().trim());
        product.setCategory(TextUtils.trimToNull(request.category()));
        product.setUom(uom);
        product.setUnitPrice(request.unitPrice());
        product.setCostPrice(request.costPrice());

        Product saved = productRepository.save(product);
        auditService.log(actorUserId, "UPDATE_PRODUCT", "PRODUCT", saved.getId(),
                "Updated product " + saved.getSku());
        return ProductResponse.from(saved);
    }

    @Override
    @Transactional
    public ProductResponse setActive(Long id, boolean active, Long actorUserId) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product", id));
        product.setActive(active);
        Product saved = productRepository.save(product);
        auditService.log(actorUserId, active ? "ACTIVATE_PRODUCT" : "DEACTIVATE_PRODUCT",
                "PRODUCT", saved.getId(), "Set product active=" + active);
        return ProductResponse.from(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductResponse> list(boolean activeOnly) {
        List<Product> products = activeOnly
                ? productRepository.findAllByActiveTrueOrderByNameAsc()
                : productRepository.findAllByOrderByNameAsc();
        return products.stream().map(ProductResponse::from).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ProductResponse getById(Long id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product", id));
        return ProductResponse.from(product);
    }

    @Override
    @Transactional(readOnly = true)
    public void assertProductExists(Long productId) {
        if (!productRepository.existsById(productId)) {
            throw new ResourceNotFoundException("Product", productId);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, ProductResponse> findByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, ProductResponse> map = new HashMap<>();
        for (Product product : productRepository.findAllById(ids)) {
            map.put(product.getId(), ProductResponse.from(product));
        }
        return map;
    }
}
