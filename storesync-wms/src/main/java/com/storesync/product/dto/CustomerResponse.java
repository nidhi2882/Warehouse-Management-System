package com.storesync.product.dto;

import com.storesync.product.Customer;

public record CustomerResponse(
        Long id,
        String name,
        String email,
        String phone,
        String shippingAddress,
        String city,
        String source
) {
    public static CustomerResponse from(Customer customer) {
        return new CustomerResponse(
                customer.getId(),
                customer.getName(),
                customer.getEmail(),
                customer.getPhone(),
                customer.getShippingAddress(),
                customer.getCity(),
                customer.getSource()
        );
    }
}
