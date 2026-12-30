package com.storesync.notification;

import com.storesync.common.api.PagedResponse;
import com.storesync.notification.dto.NotificationResponse;

public interface NotificationService {

    NotificationResponse notifyUser(
            Long userId,
            String type,
            String message,
            String referenceType,
            Long referenceId
    );

    void notifyRoleInWarehouse(
            com.storesync.user.Role role,
            Long warehouseId,
            String type,
            String message,
            String referenceType,
            Long referenceId
    );

    PagedResponse<NotificationResponse> listForUser(Long userId, boolean unreadOnly, Integer page, Integer size);

    NotificationResponse markRead(Long notificationId, Long actorUserId);

    int markAllRead(Long actorUserId);
}
