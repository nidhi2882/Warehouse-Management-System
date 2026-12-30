package com.storesync.product;

import com.storesync.product.dto.CustomerRequest;
import com.storesync.product.dto.CustomerResponse;

import java.util.List;

public interface CustomerService {

    CustomerResponse create(CustomerRequest request, Long actorUserId);

    CustomerResponse update(Long id, CustomerRequest request, Long actorUserId);

    List<CustomerResponse> list();

    CustomerResponse getById(Long id);
}
