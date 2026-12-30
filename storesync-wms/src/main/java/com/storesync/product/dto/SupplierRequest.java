package com.storesync.product.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SupplierRequest(
        @NotBlank(message = "Company name is required")
        @Size(max = 150, message = "Company name must be at most 150 characters")
        String companyName,

        @Size(max = 100, message = "Contact person must be at most 100 characters")
        String contactPerson,

        @Size(max = 20, message = "Mobile number must be at most 20 characters")
        String mobileNo,

        @Email(message = "Invalid email format")
        @Size(max = 150, message = "Email must be at most 150 characters")
        String email,

        @Size(max = 255, message = "Address must be at most 255 characters")
        String address,

        @Size(max = 80, message = "City must be at most 80 characters")
        String city
) {
}
