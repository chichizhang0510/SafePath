package com.safepathjdbc.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PasswordHasherTest {

    @Test
    void hashAndVerify() {
        String hash = PasswordHasher.hash("correct-horse-battery");
        assertTrue(PasswordHasher.verify("correct-horse-battery", hash));
        assertFalse(PasswordHasher.verify("wrong-password", hash));
    }

    @Test
    void blankPasswordRejected() {
        assertThrows(IllegalArgumentException.class, () -> PasswordHasher.hash(""));
        assertThrows(IllegalArgumentException.class, () -> PasswordHasher.hash(null));
    }
}
