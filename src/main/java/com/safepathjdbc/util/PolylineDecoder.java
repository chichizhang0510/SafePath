package com.safepathjdbc.util;

import java.util.ArrayList;
import java.util.List;

/**
 * Decodes Google Encoded Polyline Algorithm Format into WGS84 points.
 */
public final class PolylineDecoder {

    public static final class LatLng {
        public final double lat;
        public final double lng;

        public LatLng(double lat, double lng) {
            this.lat = lat;
            this.lng = lng;
        }
    }

    private PolylineDecoder() {}

    /**
     * Decode an encoded polyline. Returns an empty list for null/empty/corrupt input.
     * Truncated encodings return points decoded so far (callers should fall back if empty).
     */
    public static List<LatLng> decode(String encodedPath) {
        List<LatLng> path = new ArrayList<>();

        if (encodedPath == null || encodedPath.isEmpty()) {
            return path;
        }

        try {
            int index = 0;
            int len = encodedPath.length();
            int lat = 0;
            int lng = 0;

            while (index < len) {
                int result = 1;
                int shift = 0;
                int b;
                do {
                    if (index >= len) {
                        return path;
                    }
                    b = encodedPath.charAt(index++) - 63 - 1;
                    result += b << shift;
                    shift += 5;
                } while (b >= 0x1f && index < len);
                lat += (result & 1) != 0 ? ~(result >> 1) : (result >> 1);

                result = 1;
                shift = 0;
                do {
                    if (index >= len) {
                        return path;
                    }
                    b = encodedPath.charAt(index++) - 63 - 1;
                    result += b << shift;
                    shift += 5;
                } while (b >= 0x1f && index < len);
                lng += (result & 1) != 0 ? ~(result >> 1) : (result >> 1);

                path.add(new LatLng(lat * 1e-5, lng * 1e-5));
            }
        } catch (RuntimeException e) {
            return new ArrayList<>();
        }

        return path;
    }

    /**
     * Downsample a path to at most {@code maxPoints}, always keeping first and last.
     */
    public static List<LatLng> sample(List<LatLng> points, int maxPoints) {
        if (points == null || points.isEmpty() || maxPoints <= 0) {
            return List.of();
        }
        if (points.size() <= maxPoints) {
            return List.copyOf(points);
        }
        if (maxPoints == 1) {
            return List.of(points.get(0));
        }

        List<LatLng> sampled = new ArrayList<>(maxPoints);
        int lastIndex = points.size() - 1;
        for (int i = 0; i < maxPoints; i++) {
            int idx = (int) Math.round(i * (double) lastIndex / (maxPoints - 1));
            sampled.add(points.get(idx));
        }
        return sampled;
    }
}
