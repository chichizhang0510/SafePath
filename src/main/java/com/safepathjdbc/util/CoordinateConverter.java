package com.safepathjdbc.util;

/**
 * @deprecated Prefer {@link com.safepathjdbc.geo.CoordinateConverter}.
 * Kept for binary/source compatibility with existing call sites.
 */
@Deprecated
public final class CoordinateConverter {

    private CoordinateConverter() {}

    public static double latToStatePlaneY(double lat) {
        return com.safepathjdbc.geo.CoordinateConverter.latToStatePlaneY(lat);
    }

    public static double lngToStatePlaneX(double lng) {
        return com.safepathjdbc.geo.CoordinateConverter.lngToStatePlaneX(lng);
    }

    public static double statePlaneYToLat(double statePlaneY) {
        return com.safepathjdbc.geo.CoordinateConverter.statePlaneYToLat(statePlaneY);
    }

    public static double statePlaneXToLng(double statePlaneX) {
        return com.safepathjdbc.geo.CoordinateConverter.statePlaneXToLng(statePlaneX);
    }
}
