package com.safepathjdbc.geo;

/**
 * Immutable WGS84 coordinate.
 */
public record LatLng(double lat, double lng) {
    public LatLng {
        if (Double.isNaN(lat) || Double.isNaN(lng) || Double.isInfinite(lat) || Double.isInfinite(lng)) {
            throw new IllegalArgumentException("lat/lng must be finite numbers");
        }
    }
}
