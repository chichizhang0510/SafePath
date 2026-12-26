package com.safepathjdbc.util;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Ensures core schema exists. Idempotent; safe to call on every request/startup.
 */
public final class DatabaseInitializer {

    private static final Logger log = LoggerFactory.getLogger(DatabaseInitializer.class);
    private static volatile boolean initialized = false;
    private static final Object lock = new Object();

    private DatabaseInitializer() {}

    public static void initializeIfNeeded() throws SQLException {
        if (initialized) {
            return;
        }
        synchronized (lock) {
            if (initialized) {
                return;
            }
            try (Connection conn = ConnectionManager.getConnection()) {
                boolean usersExists = tableExists(conn, "users");
                if (!usersExists) {
                    log.info("Core schema missing; running init script");
                    try {
                        executeInitScript(conn);
                    } catch (SQLException e) {
                        log.warn("Init script failed ({}), creating core tables directly", e.getMessage());
                        createCoreTablesDirectly(conn);
                    }
                    if (!tableExists(conn, "users")) {
                        throw new SQLException("Users table verification failed after initialization");
                    }
                } else {
                    log.info("Users table present; ensuring street_segment_risk exists");
                    ensureStreetSegmentRisk(conn);
                }
                initialized = true;
            } catch (SQLException e) {
                initialized = false;
                throw e;
            } catch (Exception e) {
                initialized = false;
                throw new SQLException("Failed to initialize database: " + e.getMessage(), e);
            }
        }
    }

    public static void resetForTests() {
        initialized = false;
    }

    private static boolean tableExists(Connection conn, String table) throws SQLException {
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT 1 FROM " + table + " WHERE 1=0")) {
            return true;
        } catch (SQLException e) {
            if (isTableMissing(e)) {
                return false;
            }
            throw e;
        }
    }

    private static boolean isTableMissing(SQLException e) {
        int errorCode = e.getErrorCode();
        String sqlState = e.getSQLState();
        String msg = e.getMessage() == null ? "" : e.getMessage().toLowerCase();
        return errorCode == 1146
            || errorCode == 42104
            || "42S02".equals(sqlState)
            || (msg.contains("table") && (msg.contains("doesn't exist")
            || msg.contains("does not exist")
            || msg.contains("not found")));
    }

    private static void ensureStreetSegmentRisk(Connection conn) throws SQLException {
        if (tableExists(conn, "street_segment_risk")) {
            return;
        }
        if (!tableExists(conn, "street_segments")) {
            try (Statement stmt = conn.createStatement()) {
                stmt.execute(
                    "CREATE TABLE IF NOT EXISTS street_segments (" +
                    "unitid VARCHAR(50) PRIMARY KEY, onstreet VARCHAR(255), speedlimit INT, artclass INT, " +
                    "status VARCHAR(50), seglength INT, surfacewidth INT, slope_pct DOUBLE, owner VARCHAR(100), " +
                    "oneway CHAR(1), flow VARCHAR(50), gis_mid_x DOUBLE, gis_mid_y DOUBLE, " +
                    "start_intkey VARCHAR(50), end_intkey VARCHAR(50))");
            }
        }
        try (Statement stmt = conn.createStatement()) {
            stmt.execute(
                "CREATE TABLE IF NOT EXISTS street_segment_risk (" +
                "unitid VARCHAR(50) PRIMARY KEY, cluster_id INT NOT NULL, risk_label VARCHAR(10) NOT NULL, " +
                "risk_score DOUBLE NOT NULL, incident_density DOUBLE, night_fraction DOUBLE, " +
                "last_90d_incidents INT, model_version VARCHAR(20), override_reason VARCHAR(255), " +
                "updated_at DATETIME NOT NULL)");
            log.info("Created missing street_segment_risk table");
        }
    }

    private static void createCoreTablesDirectly(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE TABLE IF NOT EXISTS users (" +
                "user_id INT AUTO_INCREMENT PRIMARY KEY, " +
                "email VARCHAR(255) NOT NULL UNIQUE, " +
                "password_hash VARCHAR(255) NOT NULL, " +
                "created_at DATETIME DEFAULT CURRENT_TIMESTAMP)");
            stmt.execute("CREATE TABLE IF NOT EXISTS crime_reports (" +
                "report_number VARCHAR(50) PRIMARY KEY, report_datetime DATETIME, precinct VARCHAR(100), " +
                "sector VARCHAR(10), beat VARCHAR(10), mcpp_neighborhood VARCHAR(100), " +
                "blurred_address VARCHAR(255), blurred_latitude DOUBLE, blurred_longitude DOUBLE, etl_id INT)");
            stmt.execute("CREATE TABLE IF NOT EXISTS user_alerts (" +
                "alert_id INT AUTO_INCREMENT PRIMARY KEY, user_id INT NOT NULL, radius_m INT, " +
                "center_lat DOUBLE, center_lon DOUBLE, crime_type_filter VARCHAR(100), " +
                "active_flag BOOLEAN DEFAULT TRUE, created_at DATETIME DEFAULT CURRENT_TIMESTAMP, " +
                "updated_at DATETIME DEFAULT CURRENT_TIMESTAMP)");
            ensureStreetSegmentRisk(conn);
        }
    }

    private static void executeInitScript(Connection conn) throws SQLException {
        InputStream is = DatabaseInitializer.class.getClassLoader()
            .getResourceAsStream("init_schema_if_not_exists.sql");
        if (is == null) {
            throw new SQLException("Cannot find init_schema_if_not_exists.sql in classpath");
        }

        List<String> statements = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("--")) {
                    continue;
                }
                current.append(line).append(' ');
                if (trimmed.endsWith(";")) {
                    String stmt = current.toString().trim();
                    if (stmt.endsWith(";")) {
                        stmt = stmt.substring(0, stmt.length() - 1).trim();
                    }
                    if (!stmt.isEmpty()) {
                        statements.add(stmt);
                    }
                    current.setLength(0);
                }
            }
        } catch (Exception e) {
            throw new SQLException("Failed reading init script: " + e.getMessage(), e);
        }

        try (Statement stmt = conn.createStatement()) {
            for (String sql : statements) {
                try {
                    stmt.execute(sql);
                } catch (SQLException e) {
                    String msg = e.getMessage() == null ? "" : e.getMessage().toUpperCase();
                    if (msg.contains("ALREADY EXISTS") || msg.contains("DUPLICATE")) {
                        continue;
                    }
                    throw new SQLException("Failed to execute SQL: " + e.getMessage()
                        + "\nSQL: " + sql.substring(0, Math.min(200, sql.length())), e);
                }
            }
        }
        log.info("Executed {} schema statements", statements.size());
    }
}
