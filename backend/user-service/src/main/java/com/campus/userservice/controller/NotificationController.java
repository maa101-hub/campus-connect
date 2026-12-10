package com.campus.userservice.controller;

import java.util.List;
import java.util.Map;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import com.campus.userservice.entity.Notification;
import com.campus.userservice.response.ApiResponse;
import com.campus.userservice.service.NotificationService;
import com.campus.userservice.security.AuthenticatedUser;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    /**
     * GET /api/notifications?userId={userId}
     * Get all notifications for the authenticated user.
     */
    @GetMapping
    public ApiResponse<List<Notification>> getNotifications(Authentication authentication) {
        Long userId = authenticatedUserId(authentication);
        List<Notification> notifications = notificationService.getNotifications(userId);
        return ApiResponse.success(notifications, "Notifications fetched successfully");
    }

    /**
     * GET /api/notifications/unread-count?userId={userId}
     * Get the count of unread notifications.
     */
    @GetMapping("/unread-count")
    public ApiResponse<Map<String, Long>> getUnreadCount(Authentication authentication) {
        Long userId = authenticatedUserId(authentication);
        long count = notificationService.getUnreadCount(userId);
        return ApiResponse.success(Map.of("count", count), "Unread count fetched");
    }

    /**
     * POST /api/notifications/mark-all-read?userId={userId}
     * Mark all notifications as read.
     */
    @PostMapping("/mark-all-read")
    public ApiResponse<?> markAllAsRead(Authentication authentication) {
        Long userId = authenticatedUserId(authentication);
        notificationService.markAllAsRead(userId);
        return ApiResponse.success(null, "All notifications marked as read");
    }

    /**
     * POST /api/notifications/{id}/read
     * Mark a single notification as read.
     */
    @PostMapping("/{id}/read")
    public ApiResponse<?> markAsRead(Authentication authentication, @PathVariable Long id) {
        notificationService.markAsRead(id, authenticatedUserId(authentication));
        return ApiResponse.success(null, "Notification marked as read");
    }

    private Long authenticatedUserId(Authentication authentication) {
        if (authentication == null || !(authentication.getDetails() instanceof AuthenticatedUser user)
                || user.id() == null) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.UNAUTHORIZED, "Authentication is required");
        }
        return user.id();
    }
}
