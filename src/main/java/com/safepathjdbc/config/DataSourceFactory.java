package com.safepathjdbc.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;

/**
 * Builds a pooled {@link DataSource}. Callers must close {@link HikariDataSource} on shutdown.
 */
public final class DataSourceFactory {

    private static final Logger log = LoggerFactory.getLogger(DataSourceFactory.class);

    private DataSourceFactory() {}

    public static HikariDataSource create(AppConfig config) {
        HikariConfig hc = new HikariConfig();
        hc.setJdbcUrl(config.jdbcUrl());
        hc.setUsername(config.jdbcUsername());
        hc.setPassword(config.jdbcPassword());
        hc.setMaximumPoolSize(config.maximumPoolSize());
        hc.setMinimumIdle(config.minimumIdle());
        hc.setConnectionTimeout(config.connectionTimeoutMs());
        hc.setPoolName(config.poolName());
        hc.setAutoCommit(true);

        // Avoid logging password; only log host-ish URL prefix.
        String safeUrl = config.jdbcUrl() == null ? "(null)" : config.jdbcUrl().replaceAll("(?i)(password=)[^&]*", "$1***");
        log.info("Creating HikariCP pool '{}' for {}", config.poolName(), safeUrl);

        return new HikariDataSource(hc);
    }

    public static void closeQuietly(DataSource ds) {
        if (ds instanceof HikariDataSource hikari && !hikari.isClosed()) {
            hikari.close();
            log.info("HikariCP pool closed");
        }
    }
}
