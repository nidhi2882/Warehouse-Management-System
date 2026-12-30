package com.storesync.product.dto;

import com.storesync.product.Supplier;

public record SupplierResponse(
        Long id,
        String companyName,
        String contactPerson,
        String mobileNo,
        String email,
        String address,
        String city,
        boolean active
) {
    public static SupplierResponse from(Supplier supplier) {
        return new SupplierResponse(
                supplier.getId(),
                supplier.getCompanyName(),
                supplier.getContactPerson(),
                supplier.getMobileNo(),
                supplier.getEmail(),
                supplier.getAddress(),
                supplier.getCity(),
                supplier.isActive()
        );
    }
}
