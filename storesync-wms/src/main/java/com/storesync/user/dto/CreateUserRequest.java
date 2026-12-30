package com.storesync.user.dto;

import com.storesync.user.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CreateUserRequest(
        @NotBlank(message = "Name is required")
        @Size(max = 100, message = "Name must be at most 100 characters")
        String name,

        @NotBlank(message = "Email is required")
        @Email(message = "Invalid email format")
        @Size(max = 150, message = "Email must be at most 150 characters")
        String email,

        @NotBlank(message = "Password is required")
        @Size(min = 10, max = 100, message = "Password must be between 10 and 100 characters")
        String password,

        @NotNull(message = "Role is required")
        Role role,

        @Size(max = 20, message = "Phone must be at most 20 characters")
        String phone,

        @NotNull(message = "Warehouse IDs are required")
        List<Long> warehouseIds
) {
}
