package com.casualmanage.server.auth;

import java.util.Set;

public record ManagedAccountRecord(
        long accountId,
        String loginName,
        String displayName,
        AccountStatus status,
        Set<Role> roles,
        Long employeeId
) {
    public ManagedAccountRecord {
        if (accountId < 1) {
            throw new IllegalArgumentException("accountId must be positive");
        }
        if (loginName == null || loginName.isBlank()) {
            throw new IllegalArgumentException("loginName must not be blank");
        }
        if (displayName == null || displayName.isBlank()) {
            throw new IllegalArgumentException("displayName must not be blank");
        }
        if (status == null) {
            throw new IllegalArgumentException("status must not be null");
        }
        roles = Set.copyOf(roles);
        if (employeeId != null && employeeId < 1) {
            throw new IllegalArgumentException("employeeId must be positive when present");
        }
    }
}
