package com.storesync.user;

import java.util.Set;

public record UserAuthSnapshot(
        Long id,
        String name,
        String email,
        String passwordHash,
        Role role,
        String phone,
        boolean active,
        int tokenVersion,
        Set<Long> warehouseIds
) {
}
