package com.storesync.notification;

import com.storesync.common.api.PagedResponse;
import com.storesync.common.api.PaginationUtils;
import com.storesync.common.exception.ResourceNotFoundException;
import com.storesync.notification.dto.NotificationResponse;
import com.storesync.user.Role;
import com.storesync.user.UserAccessService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserAccessService userAccessService;

    @Override
    @Transactional
    public NotificationResponse notifyUser(
            Long userId,
            String type,
            String message,
            String referenceType,
            Long referenceId
    ) {
        String safeType = truncate(type, 30);
        String safeMessage = truncate(message, 255);
        String safeRefType = referenceType == null ? null : truncate(referenceType, 30);

        Notification saved = notificationRepository.save(
                new Notification(userId, safeType, safeMessage, safeRefType, referenceId));
        log.info("Notification created: id={}, userId={}, type={}, ref={}:{}",
                saved.getId(), userId, safeType, safeRefType, referenceId);
        return NotificationResponse.from(saved);
    }

    @Override
    @Transactional
    public void notifyRoleInWarehouse(
            Role role,
            Long warehouseId,
            String type,
            String message,
            String referenceType,
            Long referenceId
    ) {
        List<Long> recipientIds = userAccessService.findActiveUserIdsByRoleAndWarehouse(role, warehouseId);
        for (Long userId : recipientIds) {
            notifyUser(userId, type, message, referenceType, referenceId);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<NotificationResponse> listForUser(
            Long userId,
            boolean unreadOnly,
            Integer page,
            Integer size
    ) {
        Pageable pageable = PaginationUtils.toPageable(page, size);
        Page<Notification> result = unreadOnly
                ? notificationRepository.findByUserIdAndReadFalseOrderByCreatedAtDescIdDesc(userId, pageable)
                : notificationRepository.findByUserIdOrderByCreatedAtDescIdDesc(userId, pageable);
        return PagedResponse.from(result.map(NotificationResponse::from));
    }

    @Override
    @Transactional
    public NotificationResponse markRead(Long notificationId, Long actorUserId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification", notificationId));

        if (!notification.getUserId().equals(actorUserId)) {
            throw new AccessDeniedException("You cannot modify another user's notification");
        }

        if (!notification.isRead()) {
            notification.setRead(true);
            notification = notificationRepository.save(notification);
        }
        return NotificationResponse.from(notification);
    }

    @Override
    @Transactional
    public int markAllRead(Long actorUserId) {
        return notificationRepository.markAllReadByUserId(actorUserId);
    }

    private String truncate(String value, int maxLen) {
        if (value == null) {
            return "";
        }
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }
}
