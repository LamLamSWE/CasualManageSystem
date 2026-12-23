package com.casualmanage.server.auth;

import java.util.Set;

public record AccountRecord(
        long accountId,
        String loginName,
        String passwordHash,
        String displayName,
        AccountStatus status,
        Set<Role> roles
) {
    public AccountRecord {
        if (accountId < 1) {
            throw new IllegalArgumentException("accountId must be positive");
        }
        if (loginName == null || loginName.isBlank()) {
            throw new IllegalArgumentException("loginName must not be blank");
        }
        if (passwordHash == null || passwordHash.isBlank()) {
            throw new IllegalArgumentException("passwordHash must not be blank");
        }
        if (displayName == null || displayName.isBlank()) {
            throw new IllegalArgumentException("displayName must not be blank");
        }
        if (status == null) {
            throw new IllegalArgumentException("status must not be null");
        }
        roles = Set.copyOf(roles);
    }
}
