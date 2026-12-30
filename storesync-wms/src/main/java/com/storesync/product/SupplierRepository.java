package com.storesync.product;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SupplierRepository extends JpaRepository<Supplier, Long> {

    List<Supplier> findAllByOrderByCompanyNameAsc();

    List<Supplier> findAllByActiveTrueOrderByCompanyNameAsc();
}
