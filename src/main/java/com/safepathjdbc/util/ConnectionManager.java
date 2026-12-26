package com.safepathjdbc.util;

import com.safepathjdbc.config.DataSourceProvider;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * Thin facade over the shared HikariCP DataSource.
 * Kept for compatibility with existing DAO call sites.
 */
public final class ConnectionManager {

    private ConnectionManager() {}

    public static Connection getConnection() throws SQLException {
        return DataSourceProvider.getConnection();
    }
}
