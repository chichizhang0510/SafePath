package com.safepathjdbc.util;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;

/**
 * Thin accessor over the application {@link DataSource}.
 * Prefer injecting {@link DataSource} into repositories; this remains for
 * legacy ETL/call sites that still use the static helper.
 */
public final class ConnectionManager {

    private static final Logger log = LoggerFactory.getLogger(ConnectionManager.class);
    private static volatile DataSource dataSource;

    private ConnectionManager() {}

    public static void bind(DataSource ds) {
        dataSource = ds;
        log.info("ConnectionManager bound to DataSource");
    }

    public static void unbind() {
        dataSource = null;
    }

    public static Connection getConnection() throws SQLException {
        DataSource ds = dataSource;
        if (ds == null) {
            throw new SQLException("DataSource not initialized — application bootstrap has not run");
        }
        return ds.getConnection();
    }

    public static DataSource getDataSource() {
        DataSource ds = dataSource;
        if (ds == null) {
            throw new IllegalStateException("DataSource not initialized");
        }
        return ds;
    }
}
