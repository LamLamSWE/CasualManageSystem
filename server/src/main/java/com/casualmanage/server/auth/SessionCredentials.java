package com.casualmanage.server.auth;

public record SessionCredentials(String token, SessionPrincipal principal) {
    public SessionCredentials {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("token must not be blank");
        }
        if (principal == null) {
            throw new IllegalArgumentException("principal must not be null");
        }
    }
}
