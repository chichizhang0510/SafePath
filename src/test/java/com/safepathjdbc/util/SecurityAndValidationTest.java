package com.safepathjdbc.util;

import com.safepathjdbc.dto.AppUserDto;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecurityAndValidationTest {

    @Test
    void rejectsOutOfRangeCoordinatesAndOversizedStrings() {
        assertFalse(InputValidator.isValidLatitude(91.0));
        assertFalse(InputValidator.isValidLongitude(-181.0));
        assertTrue(InputValidator.isValidLatitude(47.6));
        assertThrows(IllegalArgumentException.class, () -> InputValidator.requireBounded("x".repeat(300), "field", 255));
        assertEquals(200, InputValidator.clampLimit(null, 200));
        assertEquals(500, InputValidator.clampLimit(5000, 200));
    }

    @Test
    void hashesAndVerifiesPasswords() {
        String hash = PasswordHasher.hash("correct horse");
        assertTrue(PasswordHasher.isHashed(hash));
        assertTrue(PasswordHasher.matches("correct horse", hash));
        assertFalse(PasswordHasher.matches("wrong", hash));
        assertTrue(PasswordHasher.matches("legacy", "legacy"));
    }

    @Test
    void escapesHtmlAndSerializesLocalDateTime() {
        assertEquals("&lt;script&gt;", HtmlEscaper.escape("<script>"));
        AppUserDto dto = new AppUserDto();
        dto.setUserId(1);
        dto.setEmail("a@b.c");
        dto.setCreatedAt(LocalDateTime.of(2026, 12, 26, 5, 0, 0));
        String json = JsonSupport.gson().toJson(dto);
        assertTrue(json.contains("2026-12-26T05:00:00"));
        AppUserDto parsed = JsonSupport.gson().fromJson(json, AppUserDto.class);
        assertEquals(dto.getCreatedAt(), parsed.getCreatedAt());
    }

    @Test
    void comparesSecretsAndRejectsNullBrowserOrigin() {
        assertTrue(RequestGuard.secretsEqual("token-value", "token-value"));
        assertFalse(RequestGuard.secretsEqual("token-value", "token-other"));
        assertFalse(RequestGuard.secretsEqual("token-value", null));
        assertTrue(RequestGuard.isStateChanging("POST"));
        assertFalse(RequestGuard.isStateChanging("GET"));
    }

    @Test
    void parsesJdbcUrlForPythonEnvironment() {
        var parsed = com.safepathjdbc.service.RiskScoreUpdateServiceJdbc.ParsedJdbc.from(
            "jdbc:mysql://localhost:3306/SafePath?useSSL=false");
        assertEquals("localhost", parsed.host);
        assertEquals("3306", parsed.port);
        assertEquals("SafePath", parsed.database);
    }
}
