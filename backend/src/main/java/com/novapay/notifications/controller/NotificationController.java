package com.novapay.notifications.controller;

import com.novapay.common.dto.ApiResponse;
import com.novapay.common.dto.PageResponse;
import com.novapay.identity.security.NovapayUserPrincipal;
import com.novapay.notifications.service.NotificationService;
import com.novapay.notifications.service.NotificationService.NotificationView;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public ApiResponse<PageResponse<NotificationView>> list(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(notificationService.list(
                principal.userId(), PageResponse.clampPage(page), PageResponse.clampSize(size)));
    }

    @GetMapping("/unread-count")
    public ApiResponse<Map<String, Long>> unreadCount(@AuthenticationPrincipal NovapayUserPrincipal principal) {
        return ApiResponse.ok(Map.of("count", notificationService.unreadCount(principal.userId())));
    }

    @PostMapping("/{id}/read")
    public ApiResponse<Void> markRead(
            @AuthenticationPrincipal NovapayUserPrincipal principal,
            @PathVariable UUID id) {
        notificationService.markAsRead(principal.userId(), id);
        return ApiResponse.ok("Notification marked as read", null);
    }

    @PostMapping("/read-all")
    public ApiResponse<Void> markAllRead(@AuthenticationPrincipal NovapayUserPrincipal principal) {
        notificationService.markAllAsRead(principal.userId());
        return ApiResponse.ok("All notifications marked as read", null);
    }
}
