package com.safepathjdbc.util;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * Pooled JDBC access. Callers must close connections with try-with-resources;
 * close() returns the connection to the pool.
 */
public final class ConnectionManager {
    private static final Object LOCK = new Object();
    private static volatile HikariDataSource dataSource;

    static {
        Runtime.getRuntime().addShutdownHook(new Thread(ConnectionManager::shutdown, "safepath-pool-shutdown"));
    }

    private ConnectionManager() {}

    public static Connection getConnection() throws SQLException {
        return dataSource().getConnection();
    }

    public static HikariDataSource dataSource() {
        HikariDataSource current = dataSource;
        if (current != null && !current.isClosed()) {
            return current;
        }
        synchronized (LOCK) {
            if (dataSource == null || dataSource.isClosed()) {
                dataSource = createDataSource();
            }
            return dataSource;
        }
    }

    public static void shutdown() {
        synchronized (LOCK) {
            if (dataSource != null && !dataSource.isClosed()) {
                dataSource.close();
            }
            dataSource = null;
        }
    }

    /**
     * Recreate the pool after test configuration changes.
     */
    public static void resetForTests() {
        shutdown();
    }

    private static HikariDataSource createDataSource() {
        AppConfig.validateForRuntime();

        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(AppConfig.jdbcUrl());
        config.setUsername(AppConfig.jdbcUsername() == null ? "" : AppConfig.jdbcUsername());
        config.setPassword(AppConfig.jdbcPassword());
        config.setMaximumPoolSize(AppConfig.poolMaxSize());
        config.setMinimumIdle(Math.min(AppConfig.poolMinIdle(), AppConfig.poolMaxSize()));
        config.setConnectionTimeout(AppConfig.poolConnectionTimeoutMs());
        config.setIdleTimeout(AppConfig.poolIdleTimeoutMs());
        config.setMaxLifetime(AppConfig.poolMaxLifetimeMs());
        config.setPoolName("safepath-pool");
        config.setAutoCommit(true);
        config.setLeakDetectionThreshold(30_000);

        if (AppConfig.isH2()) {
            config.setDriverClassName("org.h2.Driver");
        } else {
            config.setDriverClassName("com.mysql.cj.jdbc.Driver");
            config.addDataSourceProperty("cachePrepStmts", "true");
            config.addDataSourceProperty("prepStmtCacheSize", "250");
            config.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");
        }

        return new HikariDataSource(config);
    }
}
