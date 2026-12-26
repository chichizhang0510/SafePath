package com.safepathjdbc.util;

import org.mindrot.jbcrypt.BCrypt;

/**
 * Password hashing with BCrypt. Existing plaintext values are accepted once
 * and upgraded on the next successful write path.
 */
public final class PasswordHasher {
    private PasswordHasher() {}

    public static String hash(String plaintext) {
        if (plaintext == null || plaintext.isBlank()) {
            throw new IllegalArgumentException("password is required");
        }
        if (plaintext.length() > 72) {
            throw new IllegalArgumentException("password exceeds 72 characters");
        }
        return BCrypt.hashpw(plaintext, BCrypt.gensalt(10));
    }

    public static boolean matches(String plaintext, String stored) {
        if (plaintext == null || stored == null || stored.isBlank()) {
            return false;
        }
        if (isHashed(stored)) {
            try {
                return BCrypt.checkpw(plaintext, stored);
            } catch (IllegalArgumentException e) {
                return false;
            }
        }
        return stored.equals(plaintext);
    }

    public static boolean isHashed(String stored) {
        return stored != null && (stored.startsWith("$2a$") || stored.startsWith("$2b$") || stored.startsWith("$2y$"));
    }
}
