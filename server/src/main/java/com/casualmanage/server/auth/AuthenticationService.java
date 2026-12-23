package com.casualmanage.server.auth;

import java.sql.SQLException;
import java.util.Optional;

public final class AuthenticationService {
    private final AccountRepository accountRepository;
    private final PasswordHasher passwordHasher;
    private final SessionRegistry sessionRegistry;
    private final String dummyPasswordHash;
    private final LoginAttemptLimiter loginAttemptLimiter;

    public AuthenticationService(
            AccountRepository accountRepository,
            PasswordHasher passwordHasher,
            SessionRegistry sessionRegistry
    ) {
        if (accountRepository == null || passwordHasher == null || sessionRegistry == null) {
            throw new IllegalArgumentException("Authentication dependencies are required");
        }
        this.accountRepository = accountRepository;
        this.passwordHasher = passwordHasher;
        this.sessionRegistry = sessionRegistry;
        this.dummyPasswordHash = passwordHasher.createDummyHash();
        this.loginAttemptLimiter = new LoginAttemptLimiter();
    }

    public Optional<SessionCredentials> authenticate(String loginName, char[] password)
            throws SQLException, LoginRateLimitException {
        String normalizedLoginName = loginName == null || loginName.isBlank()
                ? ""
                : JdbcAccountRepository.normalizeLoginName(loginName);
        loginAttemptLimiter.checkAllowed(normalizedLoginName);

        if (loginName == null || loginName.isBlank() || password == null || password.length == 0) {
            verifyDummy(password);
            loginAttemptLimiter.recordFailure(normalizedLoginName);
            return Optional.empty();
        }

        Optional<AccountRecord> account = accountRepository.findByLoginName(normalizedLoginName);
        if (account.isEmpty()) {
            passwordHasher.matches(password, dummyPasswordHash);
            loginAttemptLimiter.recordFailure(normalizedLoginName);
            return Optional.empty();
        }

        AccountRecord record = account.get();
        boolean passwordMatches = passwordHasher.matches(password, record.passwordHash());
        if (!passwordMatches || record.status() != AccountStatus.ACTIVE || record.roles().isEmpty()) {
            loginAttemptLimiter.recordFailure(normalizedLoginName);
            return Optional.empty();
        }
        loginAttemptLimiter.clear(normalizedLoginName);
        return Optional.of(sessionRegistry.issue(record));
    }

    private void verifyDummy(char[] password) {
        if (password != null && password.length > 0) {
            passwordHasher.matches(password, dummyPasswordHash);
        }
    }
}
