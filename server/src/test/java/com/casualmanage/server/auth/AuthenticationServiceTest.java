package com.casualmanage.server.auth;

import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthenticationServiceTest {
    @Test
    void issuesSessionOnlyForActiveAccountWithCorrectPassword() throws Exception {
        PasswordHasher hasher = new PasswordHasher();
        char[] password = "correct password".toCharArray();
        String hash = hasher.hash(password);
        AccountRecord activeAccount = new AccountRecord(
                17L,
                "security",
                hash,
                "Security User",
                AccountStatus.ACTIVE,
                EnumSet.of(Role.SECURITY)
        );
        SessionRegistry sessions = new SessionRegistry(java.time.Duration.ofMinutes(30));
        AuthenticationService service = new AuthenticationService(
                loginName -> "security".equals(loginName)
                        ? Optional.of(activeAccount)
                        : Optional.empty(),
                hasher,
                sessions
        );

        assertTrue(service.authenticate(" SECURITY ", password).isPresent());
        assertTrue(service.authenticate("security", "incorrect".toCharArray()).isEmpty());
        assertTrue(service.authenticate("unknown", "incorrect".toCharArray()).isEmpty());
        assertTrue(sessions.activeSessionCount() == 1);
    }

    @Test
    void refusesDisabledAccount() throws Exception {
        PasswordHasher hasher = new PasswordHasher();
        char[] password = "correct password".toCharArray();
        AccountRecord disabledAccount = new AccountRecord(
                18L,
                "disabled",
                hasher.hash(password),
                "Disabled User",
                AccountStatus.DISABLED,
                EnumSet.of(Role.CASUAL)
        );
        SessionRegistry sessions = new SessionRegistry(java.time.Duration.ofMinutes(30));
        AuthenticationService service = new AuthenticationService(
                loginName -> Optional.of(disabledAccount),
                hasher,
                sessions
        );

        assertTrue(service.authenticate("disabled", password).isEmpty());
        assertTrue(sessions.activeSessionCount() == 0);
    }
}
