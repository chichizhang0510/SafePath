package com.safepathjdbc.config;

import org.junit.jupiter.api.Test;

import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class AppConfigTest {

    @Test
    void loadsFromProperties() {
        Properties props = new Properties();
        props.setProperty("jdbc.url", "jdbc:h2:mem:test");
        props.setProperty("jdbc.username", "sa");
        props.setProperty("jdbc.password", "");
        props.setProperty("db.pool.maximumPoolSize", "5");
        props.setProperty("safepath.risk.startup.enabled", "false");
        props.setProperty("safepath.admin.token", "");

        AppConfig config = AppConfig.fromProperties(props);
        assertEquals("jdbc:h2:mem:test", config.jdbcUrl());
        assertEquals("sa", config.jdbcUsername());
        assertEquals(5, config.maximumPoolSize());
        assertFalse(config.riskStartupEnabled());
        assertFalse(config.isAdminTokenConfigured());
    }
}
