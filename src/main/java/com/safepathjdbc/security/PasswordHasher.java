package com.safepathjdbc.security;

import org.mindrot.jbcrypt.BCrypt;

/**
 * BCrypt password hashing. Never store or log plaintext passwords.
 */
public final class PasswordHasher {

    private static final int WORK_FACTOR = 12;

    private PasswordHasher() {}

    public static String hash(String plaintext) {
        if (plaintext == null || plaintext.isBlank()) {
            throw new IllegalArgumentException("password must not be blank");
        }
        return BCrypt.hashpw(plaintext, BCrypt.gensalt(WORK_FACTOR));
    }

    public static boolean matches(String plaintext, String hash) {
        if (plaintext == null || hash == null || hash.isBlank()) {
            return false;
        }
        try {
            return BCrypt.checkpw(plaintext, hash);
        } catch (IllegalArgumentException e) {
            // Invalid hash format
            return false;
        }
    }

    /** True if the stored value already looks like a BCrypt hash. */
    public static boolean looksHashed(String value) {
        return value != null && (value.startsWith("$2a$") || value.startsWith("$2b$") || value.startsWith("$2y$"));
    }
}
