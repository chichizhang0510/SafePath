package com.safepathjdbc.util;

import com.safepathjdbc.model.StreetSegmentRisk;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpatialSegmentIndexTest {

    @AfterEach
    void tearDown() {
        SpatialSegmentIndex.invalidate();
    }

    @Test
    void findsNearestSegmentAndRejectsFarPoints() {
        List<StreetSegmentRisk> segments = new ArrayList<>();
        segments.add(segment("A", 47.6062, -122.3321, 0.2));
        segments.add(segment("B", 47.6205, -122.3493, 0.8));
        SpatialSegmentIndex.replace(segments);

        StreetSegmentRisk nearest = SpatialSegmentIndex.findNearest(47.6063, -122.3320);
        assertNotNull(nearest);
        assertEquals("A", nearest.getUnitid());

        assertNull(SpatialSegmentIndex.findNearest(47.70, -122.10));
    }

    @Test
    void lookupIsFastForManySegments() {
        List<StreetSegmentRisk> segments = new ArrayList<>();
        for (int i = 0; i < 4000; i++) {
            double lat = 47.50 + (i % 80) * 0.002;
            double lon = -122.42 + (i / 80) * 0.002;
            segments.add(segment("S" + i, lat, lon, 0.1));
        }
        SpatialSegmentIndex.replace(segments);

        long start = System.nanoTime();
        for (int i = 0; i < 500; i++) {
            SpatialSegmentIndex.findNearest(47.61, -122.33);
        }
        long elapsedMs = (System.nanoTime() - start) / 1_000_000L;
        assertTrue(elapsedMs < 500, "500 lookups should stay well under 500ms, took " + elapsedMs);
    }

    private static StreetSegmentRisk segment(String id, double lat, double lon, double score) {
        StreetSegmentRisk r = new StreetSegmentRisk();
        r.setUnitid(id);
        r.setLatitude(lat);
        r.setLongitude(lon);
        double[] plane = CoordinateConverter.wgs84ToStatePlane(lat, lon);
        r.setStatePlaneX(plane[0]);
        r.setStatePlaneY(plane[1]);
        r.setRiskScore(score);
        r.setRiskLabel(score > 0.5 ? "HIGH" : "LOW");
        return r;
    }
}
