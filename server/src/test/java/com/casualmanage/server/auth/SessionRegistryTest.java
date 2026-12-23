package com.casualmanage.server.auth;

import org.junit.jupiter.api.Test;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.EnumSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SessionRegistryTest {
    @Test
    void replacesPreviousSessionAndRevokesOnlyTheActiveToken() {
        SessionRegistry registry = new SessionRegistry(Duration.ofMinutes(30));
        AccountRecord account = account();

        SessionCredentials first = registry.issue(account);
        SessionCredentials second = registry.issue(account);

        assertTrue(registry.authenticate(first.token()).isEmpty());
        assertTrue(registry.authenticate(second.token()).isPresent());
        assertTrue(registry.revoke(second.token()));
        assertFalse(registry.revoke(second.token()));
        assertEquals(0, registry.activeSessionCount());
    }

    @Test
    void expiresIdleSession() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
        SessionRegistry registry = new SessionRegistry(Duration.ofMinutes(30), clock, new SecureRandom());
        SessionCredentials session = registry.issue(account());

        clock.advance(Duration.ofMinutes(29));
        assertTrue(registry.authenticate(session.token()).isPresent());
        clock.advance(Duration.ofMinutes(29));
        assertTrue(registry.authenticate(session.token()).isPresent());
        clock.advance(Duration.ofMinutes(31));
        assertTrue(registry.authenticate(session.token()).isEmpty());
    }

    private static AccountRecord account() {
        return new AccountRecord(
                1L,
                "security",
                "unused-test-hash",
                "Security User",
                AccountStatus.ACTIVE,
                EnumSet.of(Role.SECURITY)
        );
    }

    private static final class MutableClock extends Clock {
        private Instant current;

        private MutableClock(Instant current) {
            this.current = current;
        }

        private void advance(Duration duration) {
            current = current.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Instant instant() {
            return current;
        }
    }
}
