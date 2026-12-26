package com.safepathjdbc.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppConfigTest {

    @AfterEach
    void clear() {
        System.clearProperty("safepath.route.max-routes");
        System.clearProperty("safepath.profile");
    }

    @Test
    void systemPropertyOverridesFile() {
        System.setProperty("safepath.route.max-routes", "3");
        assertEquals(3, AppConfig.get().getInt("safepath.route.max-routes", 5));
    }

    @Test
    void booleanAndProfile() {
        System.setProperty("safepath.profile", "local");
        assertFalse(AppConfig.get().isProduction());
        System.setProperty("safepath.profile", "production");
        assertTrue(AppConfig.get().isProduction());
    }
}
