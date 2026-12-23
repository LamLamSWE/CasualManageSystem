package com.casualmanage.server.auth;

public final class LoginRateLimitException extends Exception {
    private final int retryAfterSeconds;

    public LoginRateLimitException(int retryAfterSeconds) {
        super("Login attempts are temporarily limited.");
        if (retryAfterSeconds < 1) {
            throw new IllegalArgumentException("retryAfterSeconds must be positive");
        }
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public int retryAfterSeconds() {
        return retryAfterSeconds;
    }
}
