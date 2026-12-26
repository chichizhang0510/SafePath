package com.safepathjdbc.security;

import at.favre.lib.crypto.bcrypt.BCrypt;

/**
 * BCrypt password hashing. Never store or log plaintext passwords.
 */
public final class PasswordHasher {

    private static final int COST = 12;

    private PasswordHasher() {}

    public static String hash(String plaintext) {
        if (plaintext == null || plaintext.isBlank()) {
            throw new IllegalArgumentException("password must not be blank");
        }
        return BCrypt.withDefaults().hashToString(COST, plaintext.toCharArray());
    }

    public static boolean verify(String plaintext, String hash) {
        if (plaintext == null || hash == null || hash.isBlank()) {
            return false;
        }
        BCrypt.Result result = BCrypt.verifyer().verify(plaintext.toCharArray(), hash);
        return result.verified;
    }
}
