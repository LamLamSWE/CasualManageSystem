package com.casualmanage.server.auth;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

public final class AccountManagementService {
    private final AccountManagementRepository repository;
    private final PasswordHasher passwordHasher;

    public AccountManagementService(AccountManagementRepository repository, PasswordHasher passwordHasher) {
        if (repository == null || passwordHasher == null) {
            throw new IllegalArgumentException("Account management dependencies are required");
        }
        this.repository = repository;
        this.passwordHasher = passwordHasher;
    }

    public List<ManagedAccountRecord> listAccounts() throws SQLException {
        return repository.listAccounts();
    }

    public ManagedAccountRecord createAccount(
            String loginName,
            String displayName,
            char[] password,
            Set<Role> roles,
            long actorAccountId
    ) throws SQLException {
        try {
            String normalizedLoginName = JdbcAccountRepository.normalizeLoginName(loginName);
            if (normalizedLoginName.length() > 100) {
                throw new IllegalArgumentException("loginName must not exceed 100 characters");
            }
            String normalizedDisplayName = requiredText(displayName, "displayName", 150);
            Set<Role> checkedRoles = validateRoles(roles);
            String passwordHash = passwordHasher.hash(password);
            return repository.createAccount(
                    normalizedLoginName,
                    passwordHash,
                    normalizedDisplayName,
                    checkedRoles,
                    validateActorId(actorAccountId)
            );
        } finally {
            if (password != null) {
                Arrays.fill(password, '\0');
            }
        }
    }

    public ManagedAccountRecord updateAccountStatus(long accountId, AccountStatus status, long actorAccountId)
            throws SQLException {
        validateAccountId(accountId);
        validateActorId(actorAccountId);
        if (status == null) {
            throw new IllegalArgumentException("status is required");
        }
        return repository.updateAccountStatus(accountId, status, actorAccountId);
    }

    public ManagedAccountRecord updateAccountRoles(long accountId, Set<Role> roles, long actorAccountId)
            throws SQLException {
        validateAccountId(accountId);
        validateActorId(actorAccountId);
        return repository.updateAccountRoles(accountId, validateRoles(roles), actorAccountId);
    }

    private static Set<Role> validateRoles(Set<Role> roles) {
        if (roles == null || roles.isEmpty()) {
            throw new IllegalArgumentException("At least one role is required");
        }
        for (Role role : roles) {
            if (role == null) {
                throw new IllegalArgumentException("Roles must not contain null");
            }
        }
        return Set.copyOf(roles);
    }

    private static String requiredText(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new IllegalArgumentException(field + " must not exceed " + maxLength + " characters");
        }
        return trimmed;
    }

    private static void validateAccountId(long accountId) {
        if (accountId < 1) {
            throw new IllegalArgumentException("accountId must be positive");
        }
    }

    private static long validateActorId(long actorAccountId) {
        validateAccountId(actorAccountId);
        return actorAccountId;
    }
}
