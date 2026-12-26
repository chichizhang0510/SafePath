package com.safepathjdbc.dao;

import com.safepathjdbc.model.CrimeReport;
import com.safepathjdbc.model.TripSession;
import com.safepathjdbc.util.ConnectionManager;
import com.safepathjdbc.util.DatabaseInitializer;
import com.safepathjdbc.util.SpatialSegmentIndex;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class H2IntegrationTest {

    @BeforeAll
    static void setup() throws Exception {
        System.setProperty("jdbc.url", "jdbc:h2:mem:safepath;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        System.setProperty("jdbc.username", "sa");
        System.setProperty("jdbc.password", "");
        ConnectionManager.resetForTests();
        DatabaseInitializer.initializeIfNeeded();
        try (Connection c = ConnectionManager.getConnection(); Statement st = c.createStatement()) {
            st.execute("INSERT INTO street_segments (unitid, onstreet, gis_mid_x, gis_mid_y) VALUES ('SEG1', 'Pike', -122.3321, 47.6062)");
            st.execute("INSERT INTO street_segment_risk (unitid, cluster_id, risk_label, risk_score, incident_density, night_fraction, last_90d_incidents, model_version, override_reason, updated_at) VALUES ('SEG1', 1, 'LOW', 0.2, 0.01, 0.1, 2, 'test', 'fixture', CURRENT_TIMESTAMP)");
        }
    }

    @AfterAll
    static void shutdown() {
        SpatialSegmentIndex.invalidate();
        ConnectionManager.shutdown();
        System.clearProperty("jdbc.url");
        System.clearProperty("jdbc.username");
        System.clearProperty("jdbc.password");
    }

    @Test
    void poolHandsOutUsableConnections() throws Exception {
        try (Connection c = ConnectionManager.getConnection()) {
            assertFalse(c.isClosed());
            assertNotNull(c.getMetaData());
        }
        try (Connection c = ConnectionManager.getConnection()) {
            assertFalse(c.isClosed());
        }
    }

    @Test
    void crimeBoundsQueryAndTripLifecycle() throws Exception {
        CrimeReportDao crimeDao = new CrimeReportDao();
        CrimeReport report = new CrimeReport();
        report.setReportNumber("R-1");
        report.setReportDatetime(LocalDateTime.now());
        report.setPrecinct("WEST");
        report.setBlurredLatitude(47.61);
        report.setBlurredLongitude(-122.33);
        crimeDao.create(report);

        List<CrimeReport> found = crimeDao.findInBounds(47.60, 47.62, -122.34, -122.32, null, null, 10);
        assertEquals(1, found.size());

        TripSessionDao tripDao = new TripSessionDao();
        TripSession trip = new TripSession();
        trip.setTripId(UUID.randomUUID().toString());
        trip.setShareToken("abc123token");
        trip.setOriginLat(47.61);
        trip.setOriginLon(-122.33);
        trip.setDestLat(47.62);
        trip.setDestLon(-122.34);
        trip.setExpectedArrivalAt(LocalDateTime.now().plusMinutes(20));
        trip.setStatus("ACTIVE");
        tripDao.create(trip);

        assertNotNull(tripDao.findByShareToken("abc123token"));
        assertTrue(tripDao.updateLocation(trip.getTripId(), 47.611, -122.331));
        assertTrue(tripDao.markSos(trip.getTripId(), 47.611, -122.331, "need help"));
        assertEquals("SOS", tripDao.findById(trip.getTripId()).getStatus());
    }

    @Test
    void nearestSegmentUsesSpatialIndex() throws Exception {
        StreetSegmentRiskDao dao = new StreetSegmentRiskDao();
        SpatialSegmentIndex.invalidate();
        var nearest = dao.findNearestSegment(47.6062, -122.3321);
        assertNotNull(nearest);
        assertEquals("SEG1", nearest.getUnitid());
    }
}
