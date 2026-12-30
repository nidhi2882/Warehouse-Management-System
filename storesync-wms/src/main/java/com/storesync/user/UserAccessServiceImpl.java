package com.storesync.user;

import com.storesync.warehouse.Warehouse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserAccessServiceImpl implements UserAccessService {

    private final UserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public Optional<UserAuthSnapshot> findAuthSnapshotByEmail(String email) {
        return userRepository.findWithWarehousesByEmailIgnoreCase(email).map(this::toSnapshot);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserAuthSnapshot> findAuthSnapshotById(Long userId) {
        return userRepository.findWithWarehousesById(userId).map(this::toSnapshot);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isOwner(Long userId) {
        return userRepository.findById(userId)
                .filter(User::isActive)
                .map(user -> user.getRole() == Role.OWNER)
                .orElse(false);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasWarehouseAccess(Long userId, Long warehouseId) {
        return userRepository.findById(userId)
                .filter(User::isActive)
                .map(user -> user.getRole() == Role.OWNER
                        || userRepository.existsByIdAndWarehouses_Id(userId, warehouseId))
                .orElse(false);
    }

    @Override
    @Transactional(readOnly = true)
    public Set<Long> getAssignedWarehouseIds(Long userId) {
        return userRepository.findWithWarehousesById(userId)
                .filter(User::isActive)
                .map(user -> user.getWarehouses().stream()
                        .map(Warehouse::getId)
                        .collect(Collectors.toUnmodifiableSet()))
                .orElse(Set.of());
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> findActiveUserIdsByRoleAndWarehouse(Role role, Long warehouseId) {
        return userRepository.findActiveUserIdsByRoleAndWarehouse(role, warehouseId);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isActiveWorkerInWarehouse(Long userId, Long warehouseId) {
        if (userId == null || warehouseId == null) {
            return false;
        }
        return userRepository.findById(userId)
                .filter(User::isActive)
                .filter(user -> user.getRole() == Role.WORKER)
                .map(user -> userRepository.existsByIdAndWarehouses_Id(userId, warehouseId))
                .orElse(false);
    }

    private UserAuthSnapshot toSnapshot(User user) {
        Set<Long> warehouseIds = user.getWarehouses().stream()
                .map(Warehouse::getId)
                .collect(Collectors.toUnmodifiableSet());
        return new UserAuthSnapshot(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getPasswordHash(),
                user.getRole(),
                user.getPhone(),
                user.isActive(),
                user.getTokenVersion(),
                warehouseIds
        );
    }
}
