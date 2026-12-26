package com.safepathjdbc.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Process-wide HikariCP DataSource. Replaces raw DriverManager usage.
 */
public final class DataSourceProvider {

    private static final Logger log = LoggerFactory.getLogger(DataSourceProvider.class);
    private static final AtomicReference<HikariDataSource> REF = new AtomicReference<>();

    private DataSourceProvider() {}

    public static DataSource get() {
        HikariDataSource existing = REF.get();
        if (existing != null && !existing.isClosed()) {
            return existing;
        }
        synchronized (DataSourceProvider.class) {
            existing = REF.get();
            if (existing != null && !existing.isClosed()) {
                return existing;
            }
            HikariDataSource created = create();
            REF.set(created);
            return created;
        }
    }

    public static Connection getConnection() throws SQLException {
        return get().getConnection();
    }

    public static void shutdown() {
        HikariDataSource ds = REF.getAndSet(null);
        if (ds != null && !ds.isClosed()) {
            log.info("Shutting down connection pool {}", ds.getPoolName());
            ds.close();
        }
    }

    /** Test seam: replace the live pool (closes previous). */
    public static void override(HikariDataSource dataSource) {
        HikariDataSource prev = REF.getAndSet(dataSource);
        if (prev != null && prev != dataSource && !prev.isClosed()) {
            prev.close();
        }
    }

    private static HikariDataSource create() {
        AppConfig cfg = AppConfig.get();
        AppConfig.logSafeSummary();

        HikariConfig hc = new HikariConfig();
        hc.setJdbcUrl(cfg.jdbcUrl());
        hc.setUsername(cfg.jdbcUsername());
        hc.setPassword(cfg.jdbcPassword());
        hc.setMaximumPoolSize(cfg.getInt("db.pool.maximumPoolSize", 10));
        hc.setMinimumIdle(cfg.getInt("db.pool.minimumIdle", 2));
        hc.setConnectionTimeout(cfg.getInt("db.pool.connectionTimeoutMs", 30000));
        hc.setPoolName(cfg.get("db.pool.poolName", "safepath-pool"));
        hc.setAutoCommit(true);

        String url = cfg.jdbcUrl().toLowerCase();
        if (url.contains("mysql")) {
            hc.setDriverClassName("com.mysql.cj.jdbc.Driver");
        } else if (url.contains("h2")) {
            hc.setDriverClassName("org.h2.Driver");
        }

        log.info("Initializing HikariCP pool {}", hc.getPoolName());
        return new HikariDataSource(hc);
    }
}
