package com.safepathjdbc.geo;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SegmentRiskIndexTest {

    private SegmentRiskIndex index;

    @BeforeEach
    void setUp() {
        index = new SegmentRiskIndex(5000.0, 500.0);
        double x = CoordinateConverter.lngToStatePlaneX(CoordinateConverter.REF_LNG);
        double y = CoordinateConverter.latToStatePlaneY(CoordinateConverter.REF_LAT);
        index.rebuild(List.of(
            new SegmentPoint("A", x, y, 2.5, "LOW"),
            new SegmentPoint("B", x + 2000, y + 2000, 8.0, "HIGH"),
            new SegmentPoint("C", x - 100, y + 50, 4.0, "MED")
        ));
    }

    @Test
    void findsNearestNearReference() {
        Optional<SegmentPoint> nearest = index.findNearest(CoordinateConverter.REF_LAT, CoordinateConverter.REF_LNG);
        assertTrue(nearest.isPresent());
        assertEquals("A", nearest.get().unitid());
        assertEquals(2.5, nearest.get().riskScore());
    }

    @Test
    void prefersCloserNeighbor() {
        double lat = CoordinateConverter.statePlaneYToLat(
            CoordinateConverter.latToStatePlaneY(CoordinateConverter.REF_LAT) + 40);
        double lng = CoordinateConverter.statePlaneXToLng(
            CoordinateConverter.lngToStatePlaneX(CoordinateConverter.REF_LNG) - 80);
        Optional<SegmentPoint> nearest = index.findNearest(lat, lng);
        assertTrue(nearest.isPresent());
        assertEquals("C", nearest.get().unitid());
    }

    @Test
    void emptyIndexReturnsEmpty() {
        SegmentRiskIndex empty = new SegmentRiskIndex(5000, 500);
        assertTrue(empty.findNearest(47.6, -122.3).isEmpty());
    }

    @Test
    void farAwayMissesWithinRadius() {
        Optional<SegmentPoint> nearest = index.findNearest(0.0, 0.0);
        assertTrue(nearest.isEmpty());
    }
}
