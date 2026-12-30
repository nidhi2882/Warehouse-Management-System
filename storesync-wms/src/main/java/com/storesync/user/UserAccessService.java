package com.storesync.user;

import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface UserAccessService {

    Optional<UserAuthSnapshot> findAuthSnapshotByEmail(String email);

    Optional<UserAuthSnapshot> findAuthSnapshotById(Long userId);

    boolean isOwner(Long userId);

    boolean hasWarehouseAccess(Long userId, Long warehouseId);

    Set<Long> getAssignedWarehouseIds(Long userId);

    List<Long> findActiveUserIdsByRoleAndWarehouse(Role role, Long warehouseId);

    boolean isActiveWorkerInWarehouse(Long userId, Long warehouseId);
}
