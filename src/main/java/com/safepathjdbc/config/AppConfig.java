package com.safepathjdbc.config;

import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;
import java.util.Properties;

/**
 * Immutable application configuration loaded from classpath properties with
 * environment-variable overrides (never log secret values).
 */
public final class AppConfig {

    private final String jdbcUrl;
    private final String jdbcUsername;
    private final String jdbcPassword;
    private final int maximumPoolSize;
    private final int minimumIdle;
    private final long connectionTimeoutMs;
    private final String poolName;
    private final String pythonExecutable;
    private final String riskScriptRelativePath;
    private final boolean riskStartupEnabled;
    private final long riskProcessTimeoutSeconds;
    private final String adminToken;
    private final long etlMaxFileBytes;
    private final double searchRadiusStatePlane;
    private final double gridCellSize;

    private AppConfig(Properties props) {
        this.jdbcUrl = firstNonBlank(env("SAFEPATH_JDBC_URL"), props.getProperty("jdbc.url"));
        this.jdbcUsername = firstNonBlank(env("SAFEPATH_JDBC_USER"), props.getProperty("jdbc.username"));
        this.jdbcPassword = firstNonBlank(env("SAFEPATH_JDBC_PASSWORD"), props.getProperty("jdbc.password"));
        this.maximumPoolSize = parseInt(props.getProperty("db.pool.maximumPoolSize"), 10);
        this.minimumIdle = parseInt(props.getProperty("db.pool.minimumIdle"), 2);
        this.connectionTimeoutMs = parseLong(props.getProperty("db.pool.connectionTimeoutMs"), 30_000L);
        this.poolName = props.getProperty("db.pool.poolName", "SafePathPool");
        this.pythonExecutable = firstNonBlank(env("SAFEPATH_RISK_PYTHON"), props.getProperty("safepath.risk.python", "python3"));
        this.riskScriptRelativePath = props.getProperty("safepath.risk.script", "data-process-insert/segment_risk_clustering.py");
        this.riskStartupEnabled = Boolean.parseBoolean(
            firstNonBlank(env("SAFEPATH_RISK_STARTUP"), props.getProperty("safepath.risk.startup.enabled", "false")));
        this.riskProcessTimeoutSeconds = parseLong(props.getProperty("safepath.risk.process.timeoutSeconds"), 1800L);
        this.adminToken = firstNonBlank(env("SAFEPATH_ADMIN_TOKEN"), props.getProperty("safepath.admin.token", ""));
        this.etlMaxFileBytes = parseLong(props.getProperty("safepath.etl.maxFileBytes"), 52_428_800L);
        this.searchRadiusStatePlane = parseDouble(props.getProperty("safepath.risk.index.searchRadiusStatePlane"), 5000.0);
        this.gridCellSize = parseDouble(props.getProperty("safepath.risk.index.gridCellSize"), 500.0);
    }

    public static AppConfig load() {
        Properties props = new Properties();
        try (InputStream in = AppConfig.class.getClassLoader().getResourceAsStream("application.properties")) {
            if (in == null) {
                throw new IllegalStateException("application.properties not found on classpath");
            }
            props.load(in);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load application.properties", e);
        }
        return new AppConfig(props);
    }

    /** Test helper. */
    public static AppConfig fromProperties(Properties props) {
        return new AppConfig(Objects.requireNonNull(props));
    }

    public String jdbcUrl() { return jdbcUrl; }
    public String jdbcUsername() { return jdbcUsername; }
    public String jdbcPassword() { return jdbcPassword; }
    public int maximumPoolSize() { return maximumPoolSize; }
    public int minimumIdle() { return minimumIdle; }
    public long connectionTimeoutMs() { return connectionTimeoutMs; }
    public String poolName() { return poolName; }
    public String pythonExecutable() { return pythonExecutable; }
    public String riskScriptRelativePath() { return riskScriptRelativePath; }
    public boolean riskStartupEnabled() { return riskStartupEnabled; }
    public long riskProcessTimeoutSeconds() { return riskProcessTimeoutSeconds; }
    public String adminToken() { return adminToken; }
    public boolean isAdminTokenConfigured() { return adminToken != null && !adminToken.isBlank(); }
    public long etlMaxFileBytes() { return etlMaxFileBytes; }
    public double searchRadiusStatePlane() { return searchRadiusStatePlane; }
    public double gridCellSize() { return gridCellSize; }

    private static String env(String key) {
        String v = System.getenv(key);
        return v == null ? null : v.trim();
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) return a;
        return b;
    }

    private static int parseInt(String v, int def) {
        try {
            return v == null ? def : Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static long parseLong(String v, long def) {
        try {
            return v == null ? def : Long.parseLong(v.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static double parseDouble(String v, double def) {
        try {
            return v == null ? def : Double.parseDouble(v.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
