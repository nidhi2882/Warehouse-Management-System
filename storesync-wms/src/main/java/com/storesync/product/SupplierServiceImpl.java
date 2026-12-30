package com.storesync.product;

import com.storesync.common.audit.AuditService;
import com.storesync.common.exception.BusinessRuleException;
import com.storesync.common.exception.ResourceNotFoundException;
import com.storesync.common.util.TextUtils;
import com.storesync.product.dto.ReplaceSupplierProductsRequest.SupplierProductItem;
import com.storesync.product.dto.SupplierProductResponse;
import com.storesync.product.dto.SupplierRequest;
import com.storesync.product.dto.SupplierResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class SupplierServiceImpl implements SupplierService {

    private final SupplierRepository supplierRepository;
    private final SupplierProductRepository supplierProductRepository;
    private final ProductRepository productRepository;
    private final AuditService auditService;

    @Override
    @Transactional
    public SupplierResponse create(SupplierRequest request, Long actorUserId) {
        Supplier supplier = new Supplier(
                request.companyName().trim(),
                TextUtils.trimToNull(request.contactPerson()),
                TextUtils.trimToNull(request.mobileNo()),
                TextUtils.trimToNull(request.email()),
                TextUtils.trimToNull(request.address()),
                TextUtils.trimToNull(request.city())
        );
        Supplier saved = supplierRepository.save(supplier);
        auditService.log(actorUserId, "CREATE_SUPPLIER", "SUPPLIER", saved.getId(),
                "Created supplier " + saved.getCompanyName());
        log.info("Created supplier id={}, companyName={}", saved.getId(), saved.getCompanyName());
        return SupplierResponse.from(saved);
    }

    @Override
    @Transactional
    public SupplierResponse update(Long id, SupplierRequest request, Long actorUserId) {
        Supplier supplier = supplierRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Supplier", id));

        supplier.setCompanyName(request.companyName().trim());
        supplier.setContactPerson(TextUtils.trimToNull(request.contactPerson()));
        supplier.setMobileNo(TextUtils.trimToNull(request.mobileNo()));
        supplier.setEmail(TextUtils.trimToNull(request.email()));
        supplier.setAddress(TextUtils.trimToNull(request.address()));
        supplier.setCity(TextUtils.trimToNull(request.city()));

        Supplier saved = supplierRepository.save(supplier);
        auditService.log(actorUserId, "UPDATE_SUPPLIER", "SUPPLIER", saved.getId(),
                "Updated supplier " + saved.getCompanyName());
        return SupplierResponse.from(saved);
    }

    @Override
    @Transactional
    public SupplierResponse setActive(Long id, boolean active, Long actorUserId) {
        Supplier supplier = supplierRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Supplier", id));
        supplier.setActive(active);
        Supplier saved = supplierRepository.save(supplier);
        auditService.log(actorUserId, active ? "ACTIVATE_SUPPLIER" : "DEACTIVATE_SUPPLIER",
                "SUPPLIER", saved.getId(), "Set supplier active=" + active);
        return SupplierResponse.from(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SupplierResponse> list(boolean activeOnly) {
        List<Supplier> suppliers = activeOnly
                ? supplierRepository.findAllByActiveTrueOrderByCompanyNameAsc()
                : supplierRepository.findAllByOrderByCompanyNameAsc();
        return suppliers.stream().map(SupplierResponse::from).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public SupplierResponse getById(Long id) {
        Supplier supplier = supplierRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Supplier", id));
        return SupplierResponse.from(supplier);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SupplierProductResponse> listProducts(Long supplierId) {
        if (!supplierRepository.existsById(supplierId)) {
            throw new ResourceNotFoundException("Supplier", supplierId);
        }
        List<SupplierProduct> links = supplierProductRepository.findBySupplierIdOrderByProductIdAsc(supplierId);
        Map<Long, Product> productsById = new HashMap<>();
        for (Product product : productRepository.findAllById(
                links.stream().map(SupplierProduct::getProductId).toList())) {
            productsById.put(product.getId(), product);
        }

        List<SupplierProductResponse> result = new ArrayList<>();
        for (SupplierProduct link : links) {
            Product product = productsById.get(link.getProductId());
            if (product != null) {
                result.add(new SupplierProductResponse(
                        link.getSupplierId(),
                        product.getId(),
                        product.getSku(),
                        product.getName(),
                        link.getSupplierPrice()
                ));
            }
        }
        return result;
    }

    @Override
    @Transactional
    public List<SupplierProductResponse> replaceProducts(
            Long supplierId,
            List<SupplierProductItem> items,
            Long actorUserId
    ) {
        if (!supplierRepository.existsById(supplierId)) {
            throw new ResourceNotFoundException("Supplier", supplierId);
        }

        Set<Long> seenProductIds = new HashSet<>();
        Map<Long, Product> productsById = new HashMap<>();
        for (SupplierProductItem item : items) {
            if (!seenProductIds.add(item.productId())) {
                throw new BusinessRuleException("Duplicate productId " + item.productId() + " in supplier products");
            }
            Product product = productRepository.findById(item.productId())
                    .orElseThrow(() -> new ResourceNotFoundException("Product", item.productId()));
            productsById.put(product.getId(), product);
        }

        supplierProductRepository.deleteBySupplierId(supplierId);
        supplierProductRepository.flush();

        List<SupplierProductResponse> response = new ArrayList<>();
        for (SupplierProductItem item : items) {
            SupplierProduct saved = supplierProductRepository.save(
                    new SupplierProduct(supplierId, item.productId(), item.supplierPrice()));
            Product product = productsById.get(item.productId());
            response.add(new SupplierProductResponse(
                    saved.getSupplierId(),
                    product.getId(),
                    product.getSku(),
                    product.getName(),
                    saved.getSupplierPrice()
            ));
        }

        auditService.log(actorUserId, "REPLACE_SUPPLIER_PRODUCTS", "SUPPLIER", supplierId,
                "Replaced supplier products count=" + items.size());
        return response;
    }
}
