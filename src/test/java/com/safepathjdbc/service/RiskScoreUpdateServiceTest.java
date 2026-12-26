package com.safepathjdbc.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RiskScoreUpdateServiceTest {

    @Test
    void secondTriggerIsRejectedWhileLockHeld() {
        RiskScoreUpdateServiceJdbc service = new RiskScoreUpdateServiceJdbc();
        String first = service.triggerUpdate();
        assertTrue(first != null && !first.isBlank());
        assertNull(service.triggerUpdate());
        service.shutdown();
    }

    @Test
    void parsesDatabaseNameFromJdbcUrl() {
        var parsed = RiskScoreUpdateServiceJdbc.ParsedJdbc.from(
            "jdbc:mysql://db.internal:3307/SafePath?serverTimezone=UTC");
        assertEquals("db.internal", parsed.host);
        assertEquals("3307", parsed.port);
        assertEquals("SafePath", parsed.database);
    }
}
