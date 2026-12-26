package com.safepathjdbc.dao;

import com.safepathjdbc.config.DataSourceProvider;
import com.safepathjdbc.model.StreetSegmentRisk;
import com.safepathjdbc.util.CoordinateConverter;
import com.safepathjdbc.util.DatabaseInitializer;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class StreetSegmentRiskDaoIntegrationTest {

    private HikariDataSource ds;

    @BeforeEach
    void setUp() throws Exception {
        DatabaseInitializer.resetForTests();
        HikariConfig cfg = new HikariConfig();
        cfg.setJdbcUrl("jdbc:h2:mem:safepath_seg_" + System.nanoTime() + ";MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE");
        cfg.setUsername("sa");
        cfg.setPassword("");
        cfg.setMaximumPoolSize(4);
        ds = new HikariDataSource(cfg);
        DataSourceProvider.override(ds);

        try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
            st.execute("CREATE TABLE street_segments (" +
                "unitid VARCHAR(50) PRIMARY KEY, onstreet VARCHAR(255), " +
                "gis_mid_x DOUBLE, gis_mid_y DOUBLE)");
            st.execute("CREATE TABLE street_segment_risk (" +
                "unitid VARCHAR(50) PRIMARY KEY, cluster_id INT NOT NULL, risk_label VARCHAR(10) NOT NULL, " +
                "risk_score DOUBLE NOT NULL, incident_density DOUBLE, night_fraction DOUBLE, " +
                "last_90d_incidents INT, model_version VARCHAR(20), override_reason VARCHAR(255), " +
                "updated_at TIMESTAMP NOT NULL)");

            double lat = 47.6062;
            double lng = -122.3321;
            double x = CoordinateConverter.lngToStatePlaneX(lng);
            double y = CoordinateConverter.latToStatePlaneY(lat);

            st.execute("INSERT INTO street_segments (unitid, onstreet, gis_mid_x, gis_mid_y) VALUES (" +
                "'SEG1', 'Test St', " + x + ", " + y + ")");
            st.execute("INSERT INTO street_segment_risk (unitid, cluster_id, risk_label, risk_score, updated_at) VALUES (" +
                "'SEG1', 1, 'HIGH', 7.5, TIMESTAMP '" + Timestamp.valueOf(LocalDateTime.now()) + "')");
        }
    }

    @AfterEach
    void tearDown() {
        DataSourceProvider.shutdown();
        DatabaseInitializer.resetForTests();
    }

    @Test
    void findNearestSegmentInWgs84() throws Exception {
        StreetSegmentRiskDao dao = new StreetSegmentRiskDao();
        StreetSegmentRisk risk = dao.findNearestSegment(47.6062, -122.3321);
        assertNotNull(risk);
        assertEquals("SEG1", risk.getUnitid());
        assertEquals(7.5, risk.getRiskScore(), 1e-9);
        assertEquals("HIGH", risk.getRiskLabel());
    }

    @Test
    void findWithinBoundsConvertsBackToWgs84() throws Exception {
        StreetSegmentRiskDao dao = new StreetSegmentRiskDao();
        List<StreetSegmentRisk> list = dao.findWithinBounds(-122.35, 47.58, -122.30, 47.63);
        assertFalse(list.isEmpty());
        StreetSegmentRisk r = list.get(0);
        assertEquals("SEG1", r.getUnitid());
        assertEquals(47.6062, r.getLatitude(), 1e-4);
        assertEquals(-122.3321, r.getLongitude(), 1e-4);
    }
}
