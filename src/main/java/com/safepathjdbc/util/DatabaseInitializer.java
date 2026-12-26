package com.safepathjdbc.util;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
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
 * Idempotent schema bootstrap from classpath SQL.
 */
public final class DatabaseInitializer {

    private static final Logger log = LoggerFactory.getLogger(DatabaseInitializer.class);
    private static final Object LOCK = new Object();
    private static volatile boolean initialized = false;

    private static final String[] REQUIRED_TABLES = {
        "users", "crime_reports", "street_segments", "street_segment_risk", "user_alerts"
    };

    private DatabaseInitializer() {}

    public static void initializeIfNeeded() throws SQLException {
        initializeIfNeeded(ConnectionManager.getDataSource());
    }

    public static void initializeIfNeeded(DataSource dataSource) throws SQLException {
        if (initialized) {
            return;
        }
        synchronized (LOCK) {
            if (initialized) {
                return;
            }
            try (Connection conn = dataSource.getConnection()) {
                if (!tableExists(conn, "users")) {
                    log.info("Initializing schema from classpath script...");
                    executeInitScript(conn);
                } else {
                    log.info("Core tables present; ensuring street_segment_risk exists...");
                    ensureStreetSegmentRisk(conn);
                }
                warnMissingOptionalTables(conn);
                if (!tableExists(conn, "users")) {
                    throw new SQLException("users table missing after initialization");
                }
                initialized = true;
                log.info("Database schema initialization complete");
            } catch (SQLException e) {
                initialized = false;
                throw e;
            }
        }
    }

    /** Package-visible for tests. */
    static void resetForTests() {
        initialized = false;
    }

    private static void ensureStreetSegmentRisk(Connection conn) throws SQLException {
        if (tableExists(conn, "street_segment_risk")) {
            return;
        }
        if (!tableExists(conn, "street_segments")) {
            log.warn("street_segments missing — cannot create street_segment_risk yet");
            return;
        }
        try (Statement stmt = conn.createStatement()) {
            stmt.execute(
                "CREATE TABLE IF NOT EXISTS street_segment_risk (" +
                    "unitid VARCHAR(50) PRIMARY KEY, " +
                    "cluster_id INT NOT NULL, " +
                    "risk_label VARCHAR(10) NOT NULL, " +
                    "risk_score DOUBLE NOT NULL, " +
                    "incident_density DOUBLE, " +
                    "night_fraction DOUBLE, " +
                    "last_90d_incidents INT, " +
                    "model_version VARCHAR(20), " +
                    "override_reason VARCHAR(255), " +
                    "updated_at DATETIME NOT NULL, " +
                    "FOREIGN KEY (unitid) REFERENCES street_segments(unitid) " +
                    "ON UPDATE CASCADE ON DELETE CASCADE" +
                    ")"
            );
            try {
                stmt.execute("CREATE INDEX idx_street_segments_mid ON street_segments (gis_mid_x, gis_mid_y)");
            } catch (SQLException ignored) {
                // index may already exist
            }
            log.info("Created missing street_segment_risk table");
        }
    }

    private static void warnMissingOptionalTables(Connection conn) {
        for (String table : REQUIRED_TABLES) {
            if (!tableExists(conn, table)) {
                log.warn("Expected table '{}' is missing — some features may be unavailable", table);
            }
        }
    }

    private static boolean tableExists(Connection conn, String table) {
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT 1 FROM " + table + " WHERE 1=0")) {
            return true;
        } catch (SQLException e) {
            return isTableMissing(e);
        }
    }

    private static boolean isTableMissing(SQLException e) {
        int errorCode = e.getErrorCode();
        String sqlState = e.getSQLState();
        String msg = e.getMessage() == null ? "" : e.getMessage().toLowerCase();
        return errorCode == 1146
            || errorCode == 42104
            || "42S02".equals(sqlState)
            || (msg.contains("table") && (msg.contains("doesn't exist") || msg.contains("does not exist") || msg.contains("not found")));
    }

    private static void executeInitScript(Connection conn) throws SQLException {
        InputStream is = DatabaseInitializer.class.getClassLoader()
            .getResourceAsStream("init_schema_if_not_exists.sql");
        if (is == null) {
            throw new SQLException("Cannot find init_schema_if_not_exists.sql in classpath");
        }

        List<String> statements = parseStatements(is);
        log.info("Executing {} SQL statements from init script", statements.size());

        try (Statement stmt = conn.createStatement()) {
            for (String sql : statements) {
                try {
                    stmt.execute(sql);
                } catch (SQLException e) {
                    String upper = e.getMessage() == null ? "" : e.getMessage().toUpperCase();
                    if (upper.contains("ALREADY EXISTS") || upper.contains("DUPLICATE")
                        || upper.contains("EXISTS")) {
                        continue;
                    }
                    // Index create may fail on some dialects if already present
                    if (sql.toUpperCase().contains("CREATE INDEX") && upper.contains("EXISTS")) {
                        continue;
                    }
                    log.error("SQL failed: {}", sql.substring(0, Math.min(120, sql.length())));
                    throw e;
                }
            }
        }
    }

    private static List<String> parseStatements(InputStream is) throws SQLException {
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
            if (current.length() > 0) {
                String stmt = current.toString().trim();
                if (stmt.endsWith(";")) {
                    stmt = stmt.substring(0, stmt.length() - 1).trim();
                }
                if (!stmt.isEmpty()) {
                    statements.add(stmt);
                }
            }
        } catch (Exception e) {
            throw new SQLException("Failed to parse init script: " + e.getMessage(), e);
        }
        return statements;
    }
}
