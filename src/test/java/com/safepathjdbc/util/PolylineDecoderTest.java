package com.safepathjdbc.util;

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
        // Encoded polyline for roughly (38.5, -120.2), (40.7, -120.95), (43.252, -126.453)
        String encoded = "_p~iF~ps|U_ulLnnqC_mqNvxq`@";
        List<PolylineDecoder.LatLng> points = PolylineDecoder.decode(encoded);
        assertEquals(3, points.size());
        assertEquals(38.5, points.get(0).lat, 1e-4);
        assertEquals(-120.2, points.get(0).lng, 1e-4);
        assertEquals(40.7, points.get(1).lat, 1e-4);
        assertEquals(-120.95, points.get(1).lng, 1e-4);
    }

    @Test
    void sampleKeepsEndpointsAndRespectsMax() {
        List<PolylineDecoder.LatLng> points = List.of(
            new PolylineDecoder.LatLng(1, 1),
            new PolylineDecoder.LatLng(2, 2),
            new PolylineDecoder.LatLng(3, 3),
            new PolylineDecoder.LatLng(4, 4),
            new PolylineDecoder.LatLng(5, 5)
        );
        List<PolylineDecoder.LatLng> sampled = PolylineDecoder.sample(points, 3);
        assertEquals(3, sampled.size());
        assertEquals(1.0, sampled.get(0).lat);
        assertEquals(5.0, sampled.get(2).lat);
        assertTrue(PolylineDecoder.sample(List.of(), 5).isEmpty());
        assertEquals(points, PolylineDecoder.sample(points, 10));
    }
}
