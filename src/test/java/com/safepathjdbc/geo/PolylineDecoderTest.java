package com.safepathjdbc.geo;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PolylineDecoderTest {

    @Test
    void nullAndEmptyReturnEmpty() {
        assertTrue(PolylineDecoder.decode(null).isEmpty());
        assertTrue(PolylineDecoder.decode("").isEmpty());
    }

    @Test
    void decodesKnownPolyline() {
        // Encoded polyline for a short Seattle segment (approx 47.60,-122.33)
        // Generated via Google Encoded Polyline for: (38.5, -120.2), (40.7, -120.95), (43.252, -126.453)
        String encoded = "_p~iF~ps|U_ulLnnqC_mqNvxq`@";
        List<LatLng> points = PolylineDecoder.decode(encoded);
        assertEquals(3, points.size());
        assertEquals(38.5, points.get(0).lat(), 1e-3);
        assertEquals(-120.2, points.get(0).lng(), 1e-3);
        assertEquals(40.7, points.get(1).lat(), 1e-3);
        assertEquals(-120.95, points.get(1).lng(), 1e-3);
    }

    @Test
    void truncatedEncodingReturnsEmpty() {
        assertTrue(PolylineDecoder.decode("_p~iF").isEmpty());
    }
}
