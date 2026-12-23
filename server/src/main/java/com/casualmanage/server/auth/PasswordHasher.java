package com.casualmanage.server.auth;

import at.favre.lib.crypto.bcrypt.BCrypt;

import java.security.SecureRandom;

public final class PasswordHasher {
    private static final int DEFAULT_COST = 12;
    private static final int MAX_BCRYPT_PASSWORD_BYTES = 72;

    public String hash(char[] password) {
        validatePassword(password);
        if (utf8Length(password) > MAX_BCRYPT_PASSWORD_BYTES) {
            throw new IllegalArgumentException("password exceeds BCrypt's 72-byte input limit");
        }
        return BCrypt.withDefaults().hashToString(DEFAULT_COST, password);
    }

    public boolean matches(char[] password, String encodedHash) {
        validatePassword(password);
        if (utf8Length(password) > MAX_BCRYPT_PASSWORD_BYTES) {
            return false;
        }
        if (encodedHash == null || encodedHash.isBlank()) {
            throw new IllegalArgumentException("encodedHash must not be blank");
        }
        try {
            return BCrypt.verifyer().verify(password, encodedHash).verified;
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("Stored password hash is malformed", exception);
        }
    }

    public String createDummyHash() {
        char[] randomPassword = new char[48];
        char[] alphabet = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789".toCharArray();
        SecureRandom random = new SecureRandom();
        for (int index = 0; index < randomPassword.length; index++) {
            randomPassword[index] = alphabet[random.nextInt(alphabet.length)];
        }
        try {
            return hash(randomPassword);
        } finally {
            java.util.Arrays.fill(randomPassword, '\0');
        }
    }

    private static void validatePassword(char[] password) {
        if (password == null || password.length == 0) {
            throw new IllegalArgumentException("password must not be empty");
        }
    }

    private static int utf8Length(char[] password) {
        int byteLength = 0;
        for (int index = 0; index < password.length; index++) {
            char current = password[index];
            if (current <= 0x7F) {
                byteLength++;
            } else if (current <= 0x7FF) {
                byteLength += 2;
            } else if (Character.isHighSurrogate(current)) {
                if (index + 1 >= password.length || !Character.isLowSurrogate(password[index + 1])) {
                    return Integer.MAX_VALUE;
                }
                byteLength += 4;
                index++;
            } else if (Character.isLowSurrogate(current)) {
                return Integer.MAX_VALUE;
            } else {
                byteLength += 3;
            }
            if (byteLength > MAX_BCRYPT_PASSWORD_BYTES) {
                return byteLength;
            }
        }
        return byteLength;
    }
}
