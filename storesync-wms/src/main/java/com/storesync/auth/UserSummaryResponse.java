package com.storesync.auth;

import com.storesync.user.Role;
import com.storesync.user.UserAuthSnapshot;

import java.util.List;

public record UserSummaryResponse(
        Long id,
        String name,
        String email,
        Role role,
        boolean allWarehouses,
        List<Long> warehouseIds
) {
    public static UserSummaryResponse from(UserAuthSnapshot snapshot) {
        boolean allWarehouses = snapshot.role() == Role.OWNER;
        List<Long> warehouseIds = allWarehouses
                ? List.of()
                : snapshot.warehouseIds().stream().sorted().toList();
        return new UserSummaryResponse(
                snapshot.id(),
                snapshot.name(),
                snapshot.email(),
                snapshot.role(),
                allWarehouses,
                warehouseIds
        );
    }
}
