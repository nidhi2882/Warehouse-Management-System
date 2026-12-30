package com.storesync.user;

import com.storesync.common.api.PagedResponse;
import com.storesync.common.api.PaginationUtils;
import com.storesync.common.audit.AuditService;
import com.storesync.common.exception.BusinessRuleException;
import com.storesync.common.exception.DataConflictException;
import com.storesync.common.exception.InvalidStateException;
import com.storesync.common.exception.ResourceNotFoundException;
import com.storesync.common.security.PasswordPolicy;
import com.storesync.common.util.TextUtils;
import com.storesync.user.dto.CreateUserRequest;
import com.storesync.user.dto.UpdateUserRequest;
import com.storesync.user.dto.UserResponse;
import com.storesync.warehouse.Warehouse;
import com.storesync.warehouse.WarehouseScopeService;
import com.storesync.warehouse.WarehouseService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final UserAccessService userAccessService;
    private final WarehouseService warehouseService;
    private final WarehouseScopeService warehouseScopeService;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    @Override
    @Transactional
    public UserResponse create(CreateUserRequest request, Long actorUserId) {
        if (request.role() == Role.OWNER) {
            throw new BusinessRuleException("OWNER accounts cannot be created via the API");
        }

        boolean actorIsOwner = userAccessService.isOwner(actorUserId);
        if (!actorIsOwner) {
            if (request.role() != Role.WORKER) {
                throw new AccessDeniedException("Warehouse managers can only create WORKER accounts");
            }
        }

        List<Long> warehouseIds = request.warehouseIds();
        validateNoDuplicateWarehouses(warehouseIds);
        validateRoleWarehouseCount(request.role(), warehouseIds);

        if (!actorIsOwner) {
            warehouseScopeService.assertAccess(actorUserId, warehouseIds.get(0));
        }

        PasswordPolicy.validate(request.password());

        String email = request.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new DataConflictException("Email '" + email + "' is already registered");
        }

        // Lock target warehouses ordered by id before checking one-active-WM and assigning.
        Set<Warehouse> lockedWarehouses = warehouseService.lockActiveWarehousesOrdered(warehouseIds);
        if (request.role() == Role.WAREHOUSE_MANAGER) {
            assertNoOtherActiveManager(warehouseIds, null);
        }

        User user = new User(
                request.name().trim(),
                email,
                passwordEncoder.encode(request.password()),
                request.role(),
                TextUtils.trimToNull(request.phone())
        );
        user.setWarehouses(new HashSet<>(lockedWarehouses));

        User saved = userRepository.save(user);
        auditService.log(actorUserId, "CREATE_USER", "USER", saved.getId(),
                "Created user " + saved.getEmail() + " role=" + saved.getRole());
        log.info("Created user id={}, email={}, role={}", saved.getId(), saved.getEmail(), saved.getRole());
        return UserResponse.from(saved);
    }

    @Override
    @Transactional
    public UserResponse update(Long id, UpdateUserRequest request, Long actorUserId) {
        User user = userRepository.findWithWarehousesById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", id));

        assertManagerCanManageWorker(actorUserId, user);

        String email = request.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCaseAndIdNot(email, id)) {
            throw new DataConflictException("Email '" + email + "' is already registered");
        }

        user.setName(request.name().trim());
        user.setPhone(TextUtils.trimToNull(request.phone()));
        user.setEmail(email);

        User saved = userRepository.save(user);
        auditService.log(actorUserId, "UPDATE_USER", "USER", saved.getId(),
                "Updated user " + saved.getEmail());
        log.info("Updated user id={}", saved.getId());
        return UserResponse.from(saved);
    }

    @Override
    @Transactional
    public UserResponse setActive(Long id, boolean active, Long actorUserId) {
        User user = userRepository.findWithWarehousesById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", id));

        assertManagerCanManageWorker(actorUserId, user);

        if (user.isActive() == active) {
            return UserResponse.from(user);
        }

        if (!active) {
            if (id.equals(actorUserId)) {
                throw new InvalidStateException("You cannot deactivate your own account");
            }
            if (user.getRole() == Role.OWNER && userRepository.countByRoleAndActiveTrue(Role.OWNER) <= 1) {
                throw new InvalidStateException("Cannot deactivate the last active OWNER");
            }
            user.setTokenVersion(user.getTokenVersion() + 1);
        } else if (user.getRole() == Role.WAREHOUSE_MANAGER) {
            List<Long> assignedIds = user.getWarehouses().stream().map(Warehouse::getId).toList();
            if (!assignedIds.isEmpty()) {
                warehouseService.lockActiveWarehousesOrdered(assignedIds);
                assertNoOtherActiveManager(assignedIds, user.getId());
            }
        }

        user.setActive(active);
        User saved = userRepository.save(user);
        auditService.log(actorUserId, active ? "ACTIVATE_USER" : "DEACTIVATE_USER",
                "USER", saved.getId(), "Set user active=" + active);
        log.info("Set user active={} for id={}", active, id);
        return UserResponse.from(saved);
    }

    @Override
    @Transactional
    public UserResponse assignWarehouses(Long id, List<Long> warehouseIds, Long actorUserId) {
        User user = userRepository.findWithWarehousesById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", id));

        if (user.getRole() == Role.OWNER) {
            throw new BusinessRuleException("OWNER has access to all warehouses and cannot be assigned specific warehouses");
        }

        validateNoDuplicateWarehouses(warehouseIds);
        validateRoleWarehouseCount(user.getRole(), warehouseIds);

        Set<Warehouse> lockedWarehouses = warehouseService.lockActiveWarehousesOrdered(warehouseIds);
        if (user.getRole() == Role.WAREHOUSE_MANAGER && user.isActive()) {
            assertNoOtherActiveManager(warehouseIds, user.getId());
        }

        user.setWarehouses(new HashSet<>(lockedWarehouses));
        User saved = userRepository.save(user);
        auditService.log(actorUserId, "ASSIGN_WAREHOUSES", "USER", saved.getId(),
                "Assigned warehouseIds=" + warehouseIds);
        log.info("Assigned warehouses {} to user id={}", warehouseIds, id);
        return UserResponse.from(saved);
    }

    @Override
    @Transactional
    public void changePassword(Long userId, String oldPassword, String newPassword) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", userId));

        if (!passwordEncoder.matches(oldPassword, user.getPasswordHash())) {
            throw new BusinessRuleException("Old password is incorrect");
        }
        if (oldPassword.equals(newPassword)) {
            throw new BusinessRuleException("New password must be different from the old password");
        }
        PasswordPolicy.validate(newPassword);

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.save(user);
        auditService.log(userId, "CHANGE_PASSWORD", "USER", user.getId(), "User changed password");
        log.info("User changed password: userId={}", userId);
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<UserResponse> list(
            Role role,
            Long warehouseId,
            Boolean active,
            String q,
            Integer page,
            Integer size,
            Long actorUserId
    ) {
        Pageable pageable = PaginationUtils.toPageable(page, size);
        boolean actorIsOwner = userAccessService.isOwner(actorUserId);

        if (!actorIsOwner) {
            if (role != null && role != Role.WORKER) {
                throw new AccessDeniedException("Warehouse managers can only list WORKER accounts");
            }
            if (warehouseId != null) {
                warehouseScopeService.assertAccess(actorUserId, warehouseId);
            }
        }

        Set<Long> actorWarehouses = actorIsOwner ? Set.of() : userAccessService.getAssignedWarehouseIds(actorUserId);
        String queryLower = TextUtils.trimToNull(q) != null ? q.trim().toLowerCase() : null;

        List<User> allUsers = userRepository.findAllByOrderByNameAsc();
        List<UserResponse> filtered = new ArrayList<>();
        for (User user : allUsers) {
            if (!actorIsOwner) {
                if (user.getRole() != Role.WORKER || !sharesAnyWarehouse(user, actorWarehouses)) {
                    continue;
                }
            }
            if (role != null && user.getRole() != role) {
                continue;
            }
            if (active != null && user.isActive() != active) {
                continue;
            }
            if (warehouseId != null && !hasWarehouse(user, warehouseId)) {
                continue;
            }
            if (queryLower != null) {
                boolean matchesName = user.getName().toLowerCase().contains(queryLower);
                boolean matchesEmail = user.getEmail().toLowerCase().contains(queryLower);
                if (!matchesName && !matchesEmail) {
                    continue;
                }
            }
            filtered.add(UserResponse.from(user));
        }
        return PagedResponse.fromList(filtered, pageable.getPageNumber(), pageable.getPageSize());
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getById(Long id, Long actorUserId) {
        User user = userRepository.findWithWarehousesById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", id));
        assertManagerCanManageWorker(actorUserId, user);
        return UserResponse.from(user);
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<UserResponse> listWorkersForWarehouse(
            Long warehouseId,
            Integer page,
            Integer size,
            Long actorUserId
    ) {
        warehouseScopeService.assertAccess(actorUserId, warehouseId);
        warehouseService.assertWarehouseExists(warehouseId);
        Pageable pageable = PaginationUtils.toPageable(page, size);
        Page<User> workerPage = userRepository.findActiveWorkersByWarehouse(warehouseId, pageable);
        return PagedResponse.from(workerPage.map(UserResponse::from));
    }

    private void assertManagerCanManageWorker(Long actorUserId, User targetUser) {
        if (userAccessService.isOwner(actorUserId)) {
            return;
        }
        if (targetUser.getRole() != Role.WORKER) {
            throw new AccessDeniedException("Warehouse managers can only access WORKER accounts");
        }
        Set<Long> actorWarehouses = userAccessService.getAssignedWarehouseIds(actorUserId);
        if (!sharesAnyWarehouse(targetUser, actorWarehouses)) {
            throw new AccessDeniedException("Worker is outside your assigned warehouses");
        }
    }

    private boolean sharesAnyWarehouse(User user, Set<Long> allowedWarehouses) {
        for (Warehouse wh : user.getWarehouses()) {
            if (allowedWarehouses.contains(wh.getId())) {
                return true;
            }
        }
        return false;
    }

    private boolean hasWarehouse(User user, Long warehouseId) {
        for (Warehouse wh : user.getWarehouses()) {
            if (wh.getId().equals(warehouseId)) {
                return true;
            }
        }
        return false;
    }

    private void validateNoDuplicateWarehouses(List<Long> warehouseIds) {
        Set<Long> unique = new HashSet<>(warehouseIds);
        if (unique.size() != warehouseIds.size()) {
            throw new BusinessRuleException("Duplicate warehouse IDs are not allowed");
        }
    }

    private void validateRoleWarehouseCount(Role role, List<Long> warehouseIds) {
        if (role == Role.WORKER && warehouseIds.size() != 1) {
            throw new BusinessRuleException("A WORKER must be assigned to exactly 1 warehouse");
        }
        if ((role == Role.WAREHOUSE_MANAGER || role == Role.SALES_MANAGER) && warehouseIds.isEmpty()) {
            throw new BusinessRuleException(role + " must be assigned to at least 1 warehouse");
        }
    }

    private void assertNoOtherActiveManager(List<Long> warehouseIds, Long excludeUserId) {
        List<String> conflictCodes = userRepository.findWarehouseCodesWithOtherActiveManager(warehouseIds, excludeUserId);
        if (!conflictCodes.isEmpty()) {
            throw new DataConflictException(
                    "Warehouse(s) already have an active WAREHOUSE_MANAGER: " + String.join(", ", conflictCodes));
        }
    }
}
