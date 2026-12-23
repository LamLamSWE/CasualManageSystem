package com.casualmanage.server.auth;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PasswordHasherTest {
    private final PasswordHasher hasher = new PasswordHasher();

    @Test
    void verifiesPasswordWithoutStoringPlaintext() {
        char[] password = "correct horse battery staple".toCharArray();
        String hash = hasher.hash(password);

        assertTrue(hash.startsWith("$2"));
        assertTrue(hasher.matches(password, hash));
        assertFalse(hasher.matches("incorrect".toCharArray(), hash));
    }

    @Test
    void rejectsPasswordsBeyondBcryptInputLimit() {
        char[] tooLong = "x".repeat(73).toCharArray();
        assertThrows(IllegalArgumentException.class, () -> hasher.hash(tooLong));
    }

    @Test
    void measuresBcryptLimitInUtf8BytesAndRejectsMalformedSurrogates() {
        char[] maximumMultibyte = "é".repeat(36).toCharArray();
        String hash = hasher.hash(maximumMultibyte);
        assertTrue(hasher.matches(maximumMultibyte, hash));

        assertThrows(IllegalArgumentException.class,
                () -> hasher.hash("é".repeat(37).toCharArray()));
        assertFalse(hasher.matches(new char[]{'\uD800'}, hash));
    }
}
