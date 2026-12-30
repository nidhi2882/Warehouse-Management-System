package com.storesync.notification.dto;

import com.storesync.notification.Notification;

import java.time.OffsetDateTime;

public record NotificationResponse(
        Long id,
        Long userId,
        String type,
        String message,
        String referenceType,
        Long referenceId,
        boolean read,
        OffsetDateTime createdAt
) {
    public static NotificationResponse from(Notification n) {
        return new NotificationResponse(
                n.getId(),
                n.getUserId(),
                n.getType(),
                n.getMessage(),
                n.getReferenceType(),
                n.getReferenceId(),
                n.isRead(),
                n.getCreatedAt()
        );
    }
}
