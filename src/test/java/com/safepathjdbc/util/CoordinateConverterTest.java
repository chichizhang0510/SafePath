package com.safepathjdbc.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoordinateConverterTest {

    @Test
    void seattleDowntownRoundTripIsAccurate() {
        double lat = 47.6062;
        double lon = -122.3321;
        double[] plane = CoordinateConverter.wgs84ToStatePlane(lat, lon);
        assertTrue(plane[0] > 1_200_000 && plane[0] < 1_320_000, "X should be WA North feet");
        assertTrue(plane[1] > 180_000 && plane[1] < 280_000, "Y should be WA North feet");

        double[] wgs = CoordinateConverter.statePlaneToWgs84(plane[0], plane[1]);
        assertEquals(lat, wgs[0], 1e-6);
        assertEquals(lon, wgs[1], 1e-6);
    }

    @Test
    void seattlePointsLandInWashingtonNorthFeetRange() {
        double[] downtown = CoordinateConverter.wgs84ToStatePlane(47.6062, -122.3321);
        double[] center = CoordinateConverter.wgs84ToStatePlane(47.659217, -122.300747);
        assertTrue(downtown[0] > 1_200_000 && downtown[0] < 1_320_000);
        assertTrue(downtown[1] > 180_000 && downtown[1] < 280_000);
        assertTrue(center[0] > 1_200_000 && center[0] < 1_320_000);
        assertTrue(center[1] > 180_000 && center[1] < 280_000);
    }

    @Test
    void detectsWgs84VersusStatePlane() {
        assertTrue(CoordinateConverter.looksLikeWgs84(-122.33, 47.61));
        assertFalse(CoordinateConverter.looksLikeWgs84(1_269_864.0, 229_370.0));
    }
}
