package com.campus.userservice.security;

import java.security.Principal;

public record WebSocketUserPrincipal(String email, Long userId) implements Principal {

    @Override
    public String getName() {
        return email;
    }
}
