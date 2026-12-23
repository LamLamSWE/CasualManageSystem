package com.casualmanage.server.auth;

import java.time.Instant;
import java.util.Set;

public record SessionPrincipal(
        long accountId,
        String loginName,
        String displayName,
        Set<Role> roles,
        Instant expiresAt
) {
    public SessionPrincipal {
        roles = Set.copyOf(roles);
    }
}
