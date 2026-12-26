package com.safepathjdbc.geo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Decodes Google Encoded Polyline Algorithm Format strings into WGS84 points.
 * Invalid / truncated encodings return an empty list so callers can fall back
 * to start/end locations.
 */
public final class PolylineDecoder {

    private PolylineDecoder() {}

    public static List<LatLng> decode(String encodedPath) {
        if (encodedPath == null || encodedPath.isEmpty()) {
            return List.of();
        }

        try {
            List<LatLng> path = new ArrayList<>();
            int index = 0;
            int len = encodedPath.length();
            int lat = 0;
            int lng = 0;

            while (index < len) {
                int[] latResult = decodeChunk(encodedPath, index, len);
                if (latResult == null) {
                    return List.of();
                }
                index = latResult[1];
                lat += latResult[0];

                int[] lngResult = decodeChunk(encodedPath, index, len);
                if (lngResult == null) {
                    return List.of();
                }
                index = lngResult[1];
                lng += lngResult[0];

                path.add(new LatLng(lat * 1e-5, lng * 1e-5));
            }
            return Collections.unmodifiableList(path);
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    /**
     * @return {@code [delta, nextIndex]} or null if truncated
     */
    private static int[] decodeChunk(String encodedPath, int index, int len) {
        int result = 1;
        int shift = 0;
        int b;
        do {
            if (index >= len) {
                return null;
            }
            b = encodedPath.charAt(index++) - 63 - 1;
            result += b << shift;
            shift += 5;
        } while (b >= 0x1f);
        int delta = (result & 1) != 0 ? ~(result >> 1) : (result >> 1);
        return new int[]{delta, index};
    }
}
