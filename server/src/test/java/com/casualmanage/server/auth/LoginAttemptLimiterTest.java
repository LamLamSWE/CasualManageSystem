package com.casualmanage.server.auth;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class LoginAttemptLimiterTest {
    @Test
    void locksAfterFiveFailuresAndAllowsAttemptsAfterTenMinutes() throws Exception {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
        LoginAttemptLimiter limiter = new LoginAttemptLimiter(clock);

        for (int attempt = 0; attempt < 5; attempt++) {
            limiter.recordFailure("security");
        }

        LoginRateLimitException initialLock = assertThrows(
                LoginRateLimitException.class,
                () -> limiter.checkAllowed("security")
        );
        assertEquals(600, initialLock.retryAfterSeconds());

        clock.advance(Duration.ofMinutes(10));
        assertDoesNotThrow(() -> limiter.checkAllowed("security"));
    }

    @Test
    void usesSlidingTenMinuteWindowForFailures() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
        LoginAttemptLimiter limiter = new LoginAttemptLimiter(clock);
        for (int attempt = 0; attempt < 4; attempt++) {
            limiter.recordFailure("security");
        }

        clock.advance(Duration.ofMinutes(10));
        limiter.recordFailure("security");

        assertDoesNotThrow(() -> limiter.checkAllowed("security"));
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
            if (!ZoneId.of("UTC").equals(zone)) {
                throw new IllegalArgumentException("Only UTC is supported in this test clock");
            }
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }
}
