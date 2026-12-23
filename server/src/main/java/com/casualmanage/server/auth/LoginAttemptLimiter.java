package com.casualmanage.server.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

public final class LoginAttemptLimiter {
    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final Duration FAILURE_WINDOW = Duration.ofMinutes(10);
    private static final Duration LOCKOUT_DURATION = Duration.ofMinutes(10);

    private final Clock clock;
    private final Map<String, AttemptState> attemptsByLoginName = new HashMap<>();

    public LoginAttemptLimiter() {
        this(Clock.systemUTC());
    }

    LoginAttemptLimiter(Clock clock) {
        if (clock == null) {
            throw new IllegalArgumentException("clock must not be null");
        }
        this.clock = clock;
    }

    public synchronized void checkAllowed(String normalizedLoginName) throws LoginRateLimitException {
        Instant now = clock.instant();
        AttemptState state = attemptsByLoginName.get(normalizedLoginName);
        if (state == null || state.lockedUntil == null) {
            return;
        }
        if (now.isBefore(state.lockedUntil)) {
            long secondsRemaining = Duration.between(now, state.lockedUntil).getSeconds();
            if (Duration.between(now, state.lockedUntil).getNano() > 0) {
                secondsRemaining++;
            }
            throw new LoginRateLimitException((int) secondsRemaining);
        }
        attemptsByLoginName.remove(normalizedLoginName);
    }

    public synchronized void recordFailure(String normalizedLoginName) {
        Instant now = clock.instant();
        AttemptState state = attemptsByLoginName.computeIfAbsent(normalizedLoginName, ignored -> new AttemptState());
        Instant cutoff = now.minus(FAILURE_WINDOW);
        while (!state.failures.isEmpty() && !state.failures.peekFirst().isAfter(cutoff)) {
            state.failures.removeFirst();
        }
        state.failures.addLast(now);
        if (state.failures.size() >= MAX_FAILED_ATTEMPTS) {
            state.lockedUntil = now.plus(LOCKOUT_DURATION);
        }
    }

    public synchronized void clear(String normalizedLoginName) {
        attemptsByLoginName.remove(normalizedLoginName);
    }

    private static final class AttemptState {
        private final ArrayDeque<Instant> failures = new ArrayDeque<>();
        private Instant lockedUntil;
    }
}
