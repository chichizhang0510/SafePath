package com.safepathjdbc.geo;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoordinateConverterTest {

    @Test
    void referencePointRoundTrips() {
        double x = CoordinateConverter.lngToStatePlaneX(CoordinateConverter.REF_LNG);
        double y = CoordinateConverter.latToStatePlaneY(CoordinateConverter.REF_LAT);
        assertEquals(CoordinateConverter.REF_STATE_PLANE_X, x, 1.0);
        assertEquals(CoordinateConverter.REF_STATE_PLANE_Y, y, 1.0);

        assertEquals(CoordinateConverter.REF_LAT, CoordinateConverter.statePlaneYToLat(y), 1e-6);
        assertEquals(CoordinateConverter.REF_LNG, CoordinateConverter.statePlaneXToLng(x), 1e-6);
    }

    @Test
    void nearbyPointIsMonotonic() {
        double northY = CoordinateConverter.latToStatePlaneY(CoordinateConverter.REF_LAT + 0.01);
        double southY = CoordinateConverter.latToStatePlaneY(CoordinateConverter.REF_LAT - 0.01);
        assertTrue(northY > CoordinateConverter.REF_STATE_PLANE_Y);
        assertTrue(southY < CoordinateConverter.REF_STATE_PLANE_Y);

        double eastX = CoordinateConverter.lngToStatePlaneX(CoordinateConverter.REF_LNG + 0.01);
        double westX = CoordinateConverter.lngToStatePlaneX(CoordinateConverter.REF_LNG - 0.01);
        assertTrue(eastX > CoordinateConverter.REF_STATE_PLANE_X);
        assertTrue(westX < CoordinateConverter.REF_STATE_PLANE_X);
    }
}
