package com.storesync.product;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SupplierProductRepository extends JpaRepository<SupplierProduct, SupplierProductId> {

    List<SupplierProduct> findBySupplierIdOrderByProductIdAsc(Long supplierId);

    void deleteBySupplierId(Long supplierId);
}
