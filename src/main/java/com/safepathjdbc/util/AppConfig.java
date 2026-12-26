package com.safepathjdbc.util;

import java.io.InputStream;
import java.util.Properties;

/**
 * Loads application configuration from environment variables first,
 * then classpath application.properties. Secrets are never logged.
 */
public final class AppConfig {
    private static final Properties FILE_PROPS = loadFile();

    private AppConfig() {}

    private static Properties loadFile() {
        Properties props = new Properties();
        try (InputStream in = AppConfig.class.getClassLoader().getResourceAsStream("application.properties")) {
            if (in != null) {
                props.load(in);
            }
        } catch (Exception e) {
            throw new IllegalStateException("Failed to load application.properties", e);
        }
        return props;
    }

    public static String jdbcUrl() {
        String explicit = firstNonBlank(env("JDBC_URL"), sys("jdbc.url"));
        if (explicit != null) {
            return explicit;
        }
        String host = firstNonBlank(env("DB_HOST"), "localhost");
        String port = firstNonBlank(env("DB_PORT"), "3306");
        String name = firstNonBlank(env("DB_NAME"), "SafePath");
        return "jdbc:mysql://" + host + ":" + port + "/" + name
            + "?useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true&connectTimeout=5000&socketTimeout=15000";
    }

    public static String jdbcUsername() {
        return firstNonBlank(env("JDBC_USERNAME"), env("DB_USER"), sys("jdbc.username"), file("jdbc.username"));
    }

    public static String jdbcPassword() {
        String value = firstNonBlank(env("JDBC_PASSWORD"), env("DB_PASSWORD"), sys("jdbc.password"), file("jdbc.password"));
        return value == null ? "" : value;
    }

    public static int poolMaxSize() {
        return intValue("jdbc.pool.maxSize", 10);
    }

    public static int poolMinIdle() {
        return intValue("jdbc.pool.minIdle", 2);
    }

    public static long poolConnectionTimeoutMs() {
        return longValue("jdbc.pool.connectionTimeoutMs", 5000L);
    }

    public static long poolIdleTimeoutMs() {
        return longValue("jdbc.pool.idleTimeoutMs", 600000L);
    }

    public static long poolMaxLifetimeMs() {
        return longValue("jdbc.pool.maxLifetimeMs", 1800000L);
    }

    public static String pythonExecutable() {
        return firstNonBlank(env("ETL_PYTHON"), file("etl.python.executable"), "python3");
    }

    public static String etlScriptRelativePath() {
        return firstNonBlank(file("etl.script.relativePath"), "data-process-insert/segment_risk_clustering.py");
    }

    public static int etlTimeoutSeconds() {
        return intValue("etl.timeoutSeconds", 600);
    }

    public static int etlScheduleHours() {
        return intValue("etl.scheduleHours", 6);
    }

    public static String adminToken() {
        String value = firstNonBlank(env("SAFEPATH_ADMIN_TOKEN"), file("admin.token"));
        return value == null ? "" : value;
    }

    public static boolean isH2() {
        String url = jdbcUrl();
        return url != null && url.startsWith("jdbc:h2:");
    }

    public static void validateForRuntime() {
        if (isH2()) {
            return;
        }
        if (isBlank(jdbcUsername())) {
            throw new IllegalStateException(
                "Database username is not configured. Set JDBC_USERNAME or DB_USER.");
        }
        if (jdbcPassword() == null) {
            throw new IllegalStateException(
                "Database password is not configured. Set JDBC_PASSWORD or DB_PASSWORD.");
        }
    }

    private static String file(String key) {
        String value = FILE_PROPS.getProperty(key);
        return isBlank(value) ? null : value.trim();
    }

    private static String env(String key) {
        String value = System.getenv(key);
        return isBlank(value) ? null : value.trim();
    }

    private static String sys(String key) {
        String value = System.getProperty(key);
        return isBlank(value) ? null : value.trim();
    }

    private static int intValue(String key, int fallback) {
        String raw = firstNonBlank(sys(key), file(key));
        if (raw == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static long longValue(String key, long fallback) {
        String raw = firstNonBlank(sys(key), file(key));
        if (raw == null) {
            return fallback;
        }
        try {
            return Long.parseLong(raw);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static String firstNonBlank(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            if (!isBlank(value)) {
                return value.trim();
            }
        }
        return null;
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
