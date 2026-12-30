package com.storesync.notification;

import com.storesync.common.api.ApiResponse;
import com.storesync.common.api.PagedResponse;
import com.storesync.common.security.UserPrincipal;
import com.storesync.notification.dto.NotificationResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    @GetMapping
    public ApiResponse<PagedResponse<NotificationResponse>> list(
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(defaultValue = "0") Integer page,
            @RequestParam(defaultValue = "20") Integer size,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok(notificationService.listForUser(principal.getId(), unreadOnly, page, size));
    }

    @PatchMapping("/{id}/read")
    public ApiResponse<NotificationResponse> markRead(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("Notification marked as read",
                notificationService.markRead(id, principal.getId()));
    }

    @PatchMapping("/read-all")
    public ApiResponse<Map<String, Integer>> markAllRead(@AuthenticationPrincipal UserPrincipal principal) {
        int updated = notificationService.markAllRead(principal.getId());
        return ApiResponse.ok("Notifications marked as read", Map.of("updated", updated));
    }
}
