package com.storesync.product;

import com.storesync.common.audit.AuditService;
import com.storesync.common.exception.ResourceNotFoundException;
import com.storesync.common.util.TextUtils;
import com.storesync.product.dto.CustomerRequest;
import com.storesync.product.dto.CustomerResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class CustomerServiceImpl implements CustomerService {

    private final CustomerRepository customerRepository;
    private final AuditService auditService;

    @Override
    @Transactional
    public CustomerResponse create(CustomerRequest request, Long actorUserId) {
        Customer customer = new Customer(
                request.name().trim(),
                TextUtils.trimToNull(request.email()),
                TextUtils.trimToNull(request.phone()),
                TextUtils.trimToNull(request.shippingAddress()),
                TextUtils.trimToNull(request.city()),
                TextUtils.trimToNull(request.source())
        );
        Customer saved = customerRepository.save(customer);
        auditService.log(actorUserId, "CREATE_CUSTOMER", "CUSTOMER", saved.getId(),
                "Created customer " + saved.getName());
        log.info("Created customer id={}, name={}", saved.getId(), saved.getName());
        return CustomerResponse.from(saved);
    }

    @Override
    @Transactional
    public CustomerResponse update(Long id, CustomerRequest request, Long actorUserId) {
        Customer customer = customerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Customer", id));

        customer.setName(request.name().trim());
        customer.setEmail(TextUtils.trimToNull(request.email()));
        customer.setPhone(TextUtils.trimToNull(request.phone()));
        customer.setShippingAddress(TextUtils.trimToNull(request.shippingAddress()));
        customer.setCity(TextUtils.trimToNull(request.city()));
        customer.setSource(TextUtils.trimToNull(request.source()));

        Customer saved = customerRepository.save(customer);
        auditService.log(actorUserId, "UPDATE_CUSTOMER", "CUSTOMER", saved.getId(),
                "Updated customer " + saved.getName());
        return CustomerResponse.from(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CustomerResponse> list() {
        return customerRepository.findAllByOrderByNameAsc().stream()
                .map(CustomerResponse::from)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public CustomerResponse getById(Long id) {
        Customer customer = customerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Customer", id));
        return CustomerResponse.from(customer);
    }
}
