package com.casualmanage.server.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;

public final class SessionRegistry {
    private static final int TOKEN_BYTES = 32;

    private final Duration idleTimeout;
    private final Clock clock;
    private final SecureRandom secureRandom;
    private final Map<String, SessionPrincipal> sessionsByTokenHash = new HashMap<>();
    private final Map<Long, String> tokenHashByAccountId = new HashMap<>();
    private Instant nextExpiryCleanup = Instant.MIN;

    public SessionRegistry(Duration idleTimeout) {
        this(idleTimeout, Clock.systemUTC(), new SecureRandom());
    }

    SessionRegistry(Duration idleTimeout, Clock clock, SecureRandom secureRandom) {
        if (idleTimeout == null || idleTimeout.isZero() || idleTimeout.isNegative()) {
            throw new IllegalArgumentException("idleTimeout must be positive");
        }
        if (clock == null || secureRandom == null) {
            throw new IllegalArgumentException("clock and secureRandom are required");
        }
        this.idleTimeout = idleTimeout;
        this.clock = clock;
        this.secureRandom = secureRandom;
    }

    public synchronized SessionCredentials issue(AccountRecord account) {
        purgeExpiredIfDue(clock.instant());
        byte[] tokenBytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(tokenBytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
        String tokenHash = hashToken(token);
        Instant expiresAt = clock.instant().plus(idleTimeout);
        SessionPrincipal principal = new SessionPrincipal(
                account.accountId(),
                account.loginName(),
                account.displayName(),
                account.roles(),
                expiresAt
        );

        String previousTokenHash = tokenHashByAccountId.put(account.accountId(), tokenHash);
        if (previousTokenHash != null) {
            sessionsByTokenHash.remove(previousTokenHash);
        }
        sessionsByTokenHash.put(tokenHash, principal);
        return new SessionCredentials(token, principal);
    }

    public synchronized Optional<SessionPrincipal> authenticate(String token) {
        Instant now = clock.instant();
        purgeExpiredIfDue(now);
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        String tokenHash = hashToken(token);
        SessionPrincipal principal = sessionsByTokenHash.get(tokenHash);
        if (principal == null) {
            return Optional.empty();
        }

        if (!principal.expiresAt().isAfter(now)) {
            removeSession(tokenHash, principal.accountId());
            return Optional.empty();
        }

        SessionPrincipal refreshed = new SessionPrincipal(
                principal.accountId(),
                principal.loginName(),
                principal.displayName(),
                principal.roles(),
                now.plus(idleTimeout)
        );
        sessionsByTokenHash.put(tokenHash, refreshed);
        return Optional.of(refreshed);
    }

    public synchronized boolean revoke(String token) {
        if (token == null || token.isBlank()) {
            return false;
        }
        String tokenHash = hashToken(token);
        SessionPrincipal principal = sessionsByTokenHash.get(tokenHash);
        if (principal == null) {
            return false;
        }
        removeSession(tokenHash, principal.accountId());
        return true;
    }

    public synchronized void revokeAccount(long accountId) {
        String tokenHash = tokenHashByAccountId.get(accountId);
        if (tokenHash != null) {
            removeSession(tokenHash, accountId);
        }
    }

    public synchronized int activeSessionCount() {
        purgeExpiredIfDue(clock.instant());
        return sessionsByTokenHash.size();
    }

    private void purgeExpiredIfDue(Instant now) {
        if (now.isBefore(nextExpiryCleanup)) {
            return;
        }
        Iterator<Map.Entry<String, SessionPrincipal>> iterator = sessionsByTokenHash.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, SessionPrincipal> entry = iterator.next();
            if (!entry.getValue().expiresAt().isAfter(now)) {
                tokenHashByAccountId.remove(entry.getValue().accountId(), entry.getKey());
                iterator.remove();
            }
        }
        nextExpiryCleanup = now.plusSeconds(60);
    }

    private void removeSession(String tokenHash, long accountId) {
        sessionsByTokenHash.remove(tokenHash);
        tokenHashByAccountId.remove(accountId, tokenHash);
    }

    private static String hashToken(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required by the Java runtime", exception);
        }
    }
}
