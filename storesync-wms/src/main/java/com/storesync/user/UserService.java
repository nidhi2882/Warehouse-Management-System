package com.storesync.user;

import com.storesync.common.api.PagedResponse;
import com.storesync.user.dto.CreateUserRequest;
import com.storesync.user.dto.UpdateUserRequest;
import com.storesync.user.dto.UserResponse;

import java.util.List;

public interface UserService {

    UserResponse create(CreateUserRequest request, Long actorUserId);

    UserResponse update(Long id, UpdateUserRequest request, Long actorUserId);

    UserResponse setActive(Long id, boolean active, Long actorUserId);

    UserResponse assignWarehouses(Long id, List<Long> warehouseIds, Long actorUserId);

    void changePassword(Long userId, String oldPassword, String newPassword);

    PagedResponse<UserResponse> list(
            Role role,
            Long warehouseId,
            Boolean active,
            String q,
            Integer page,
            Integer size,
            Long actorUserId
    );

    UserResponse getById(Long id, Long actorUserId);

    PagedResponse<UserResponse> listWorkersForWarehouse(
            Long warehouseId,
            Integer page,
            Integer size,
            Long actorUserId
    );
}
