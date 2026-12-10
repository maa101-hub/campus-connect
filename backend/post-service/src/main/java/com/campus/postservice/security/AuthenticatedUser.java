package com.campus.postservice.security;

public record AuthenticatedUser(Long id, String username, String collegeName) {
}
