package com.safepathjdbc.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoordinateConverterTest {

    @Test
    void referencePointRoundTripApproximate() {
        double lat = 47.659217;
        double lng = -122.300747;
        double y = CoordinateConverter.latToStatePlaneY(lat);
        double x = CoordinateConverter.lngToStatePlaneX(lng);
        assertEquals(lat, CoordinateConverter.statePlaneYToLat(y), 1e-9);
        assertEquals(lng, CoordinateConverter.statePlaneXToLng(x), 1e-9);
        assertEquals(1_269_864.0, x, 1.0);
        assertEquals(229_370.0, y, 1.0);
    }

    @Test
    void bboxConversionOrdersMinMax() {
        double[] sp = CoordinateConverter.wgs84BBoxToStatePlane(-122.4, 47.5, -122.2, 47.7);
        assertTrue(sp[0] < sp[2]);
        assertTrue(sp[1] < sp[3]);
    }

    @Test
    void plausibleAndSeattleishHelpers() {
        assertTrue(CoordinateConverter.isPlausibleWgs84(47.6, -122.3));
        assertFalse(CoordinateConverter.isPlausibleWgs84(100, 0));
        assertTrue(CoordinateConverter.isSeattleish(47.6, -122.3));
        assertFalse(CoordinateConverter.isSeattleish(40.7, -74.0));
    }
}
