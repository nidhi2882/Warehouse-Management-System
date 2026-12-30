package com.storesync.user.dto;

import com.storesync.user.Role;
import com.storesync.user.User;
import com.storesync.warehouse.Warehouse;

import java.time.OffsetDateTime;
import java.util.List;

public record UserResponse(
        Long id,
        String name,
        String email,
        Role role,
        String phone,
        boolean active,
        List<AssignedWarehouseDto> warehouses,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
    public static UserResponse from(User user) {
        List<AssignedWarehouseDto> assigned = user.getWarehouses().stream()
                .map(wh -> new AssignedWarehouseDto(wh.getId(), wh.getCode(), wh.getName(), wh.getCity()))
                .sorted(java.util.Comparator.comparing(AssignedWarehouseDto::name))
                .toList();

        return new UserResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                user.getPhone(),
                user.isActive(),
                assigned,
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }

    public record AssignedWarehouseDto(Long id, String code, String name, String city) {
    }
}
