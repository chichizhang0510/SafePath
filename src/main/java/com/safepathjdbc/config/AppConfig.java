package com.safepathjdbc.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.util.Optional;
import java.util.Properties;

/**
 * Central configuration loaded from classpath application.properties with
 * environment-variable overrides. Never logs secret values.
 */
public final class AppConfig {

    private static final Logger log = LoggerFactory.getLogger(AppConfig.class);
    private static final AppConfig INSTANCE = new AppConfig();

    private final Properties props = new Properties();

    private AppConfig() {
        try (InputStream in = AppConfig.class.getClassLoader().getResourceAsStream("application.properties")) {
            if (in != null) {
                props.load(in);
            } else {
                log.warn("application.properties not found on classpath; relying on env/system properties");
            }
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    public static AppConfig get() {
        return INSTANCE;
    }

    /** Visible for tests that need a fresh isolated config — prefer system properties. */
    static void resetForTests(Properties overlay) {
        INSTANCE.props.clear();
        if (overlay != null) {
            INSTANCE.props.putAll(overlay);
        }
    }

    public String get(String key, String defaultValue) {
        String envKey = toEnvKey(key);
        String fromEnv = System.getenv(envKey);
        if (fromEnv != null && !fromEnv.isBlank()) {
            return fromEnv;
        }
        String fromSys = System.getProperty(key);
        if (fromSys != null && !fromSys.isBlank()) {
            return fromSys;
        }
        return props.getProperty(key, defaultValue);
    }

    public String require(String key) {
        String v = get(key, null);
        if (v == null || v.isBlank()) {
            throw new IllegalStateException("Missing required config: " + key);
        }
        return v;
    }

    public int getInt(String key, int defaultValue) {
        String v = get(key, null);
        if (v == null || v.isBlank()) {
            return defaultValue;
        }
        return Integer.parseInt(v.trim());
    }

    public boolean getBoolean(String key, boolean defaultValue) {
        String v = get(key, null);
        if (v == null || v.isBlank()) {
            return defaultValue;
        }
        return Boolean.parseBoolean(v.trim());
    }

    public String jdbcUrl() {
        return get("jdbc.url", "jdbc:mysql://localhost:3306/SafePath");
    }

    public String jdbcUsername() {
        return get("jdbc.username", "safepath");
    }

    public String jdbcPassword() {
        return get("jdbc.password", "");
    }

    public Optional<String> adminApiKey() {
        String key = get("safepath.admin.api-key", "");
        if (key == null || key.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(key);
    }

    public boolean isProduction() {
        return "production".equalsIgnoreCase(get("safepath.profile", "local"));
    }

    public void assertAdminKeyConfiguredIfProduction() {
        if (isProduction() && adminApiKey().isEmpty()) {
            throw new IllegalStateException(
                "safepath.admin.api-key (or SAFEPATH_ADMIN_API_KEY) must be set when safepath.profile=production");
        }
    }

    private static String toEnvKey(String key) {
        // jdbc.url -> JDBC_URL; safepath.admin.api-key -> SAFEPATH_ADMIN_API_KEY
        return key.toUpperCase().replace('.', '_').replace('-', '_');
    }

    @Override
    public String toString() {
        return "AppConfig{jdbcUrl=" + jdbcUrl() + ", profile=" + get("safepath.profile", "local") + "}";
    }

    public static void logSafeSummary() {
        AppConfig c = get();
        log.info("SafePath config loaded: profile={}, jdbcUrlHost={}, pool={}, updateOnStartup={}",
            c.get("safepath.profile", "local"),
            sanitizeUrl(c.jdbcUrl()),
            c.get("db.pool.poolName", "safepath-pool"),
            c.getBoolean("safepath.risk.update-on-startup", false));
    }

    private static String sanitizeUrl(String url) {
        if (url == null) {
            return "null";
        }
        int at = url.indexOf('@');
        if (at > 0) {
            return "***@" + url.substring(at + 1);
        }
        // strip password query params if any
        return url.replaceAll("(?i)password=[^&]*", "password=***");
    }
}
