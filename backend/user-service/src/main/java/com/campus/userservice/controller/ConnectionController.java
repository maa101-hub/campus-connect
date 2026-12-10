package com.campus.userservice.controller;

import java.util.List;
import java.util.Map;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import com.campus.userservice.entity.Connection;
import com.campus.userservice.response.ApiResponse;
import com.campus.userservice.service.ConnectionService;
import com.campus.userservice.security.AuthenticatedUser;

@RestController
@RequestMapping("/api/connections")
public class ConnectionController {

    private final ConnectionService connectionService;

    public ConnectionController(ConnectionService connectionService) {
        this.connectionService = connectionService;
    }

    /**
     * POST /api/connections/request
     * Send a connection request.
     * Body: { "requesterId": 1, "receiverId": 2 }
     */
    @PostMapping("/request")
    public ApiResponse<Connection> sendRequest(
            Authentication authentication,
            @RequestBody Map<String, Long> body) {
        Long requesterId = authenticatedUserId(authentication);
        Long receiverId = body.get("receiverId");

        if (receiverId == null) {
            return ApiResponse.error(400, "receiverId is required", null);
        }

        try {
            Connection conn = connectionService.sendRequest(requesterId, receiverId);
            return ApiResponse.success(conn, "Connection request sent successfully");
        } catch (RuntimeException e) {
            return ApiResponse.error(400, e.getMessage(), null);
        }
    }

    /**
     * POST /api/connections/{id}/accept?userId={userId}
     * Accept a connection request.
     */
    @PostMapping("/{id}/accept")
    public ApiResponse<Connection> acceptRequest(Authentication authentication, @PathVariable Long id) {
        Long userId = authenticatedUserId(authentication);
        try {
            Connection conn = connectionService.acceptRequest(id, userId);
            return ApiResponse.success(conn, "Connection accepted");
        } catch (RuntimeException e) {
            return ApiResponse.error(400, e.getMessage(), null);
        }
    }

    /**
     * POST /api/connections/{id}/reject?userId={userId}
     * Reject a connection request.
     */
    @PostMapping("/{id}/reject")
    public ApiResponse<?> rejectRequest(Authentication authentication, @PathVariable Long id) {
        Long userId = authenticatedUserId(authentication);
        try {
            connectionService.rejectRequest(id, userId);
            return ApiResponse.success(null, "Connection rejected");
        } catch (RuntimeException e) {
            return ApiResponse.error(400, e.getMessage(), null);
        }
    }

    /**
     * GET /api/connections/pending?userId={userId}
     * Get pending connection requests for a user.
     */
    @GetMapping("/pending")
    public ApiResponse<List<Connection>> getPendingRequests(Authentication authentication) {
        Long userId = authenticatedUserId(authentication);
        List<Connection> pending = connectionService.getPendingRequests(userId);
        return ApiResponse.success(pending, "Pending requests fetched");
    }

    /**
     * GET /api/connections/friends?userId={userId}
     * Get connected user IDs.
     */
    @GetMapping("/friends")
    public ApiResponse<List<Long>> getFriends(Authentication authentication) {
        Long userId = authenticatedUserId(authentication);
        List<Long> friendIds = connectionService.getConnectedUserIds(userId);
        return ApiResponse.success(friendIds, "Friends fetched");
    }

    /**
     * GET /api/connections/status?userId1={userId1}&userId2={userId2}
     * Check connection status between two users.
     */
    @GetMapping("/status")
    public ApiResponse<Map<String, Object>> getStatus(
            Authentication authentication, @RequestParam Long userId2) {
        Long userId1 = authenticatedUserId(authentication);
        String status = connectionService.getConnectionStatus(userId1, userId2);
        Long connectionId = connectionService.getConnectionId(userId1, userId2);
        Map<String, Object> result = new java.util.HashMap<>();
        result.put("status", status);
        result.put("connectionId", connectionId);
        return ApiResponse.success(result, "Status fetched");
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
