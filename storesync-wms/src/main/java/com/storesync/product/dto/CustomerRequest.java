package com.storesync.product.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CustomerRequest(
        @NotBlank(message = "Customer name is required")
        @Size(max = 100, message = "Customer name must be at most 100 characters")
        String name,

        @Email(message = "Invalid email format")
        @Size(max = 150, message = "Email must be at most 150 characters")
        String email,

        @Size(max = 20, message = "Phone must be at most 20 characters")
        String phone,

        @Size(max = 255, message = "Shipping address must be at most 255 characters")
        String shippingAddress,

        @Size(max = 80, message = "City must be at most 80 characters")
        String city,

        @Size(max = 50, message = "Source must be at most 50 characters")
        String source
) {
}
