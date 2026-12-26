package com.safepathjdbc.util;

/**
 * Convert between WGS84 (lat/lng) and Washington State Plane North (EPSG:2855-like metres).
 * <p>
 * This is a calibrated linear approximation for the Seattle metro area.
 * Accuracy degrades away from the reference point. Prefer Proj4J for high-precision work.
 */
public final class CoordinateConverter {

    private static final double REF_LAT = 47.659217;
    private static final double REF_LNG = -122.300747;
    private static final double REF_STATE_PLANE_X = 1_269_864.0;
    private static final double REF_STATE_PLANE_Y = 229_370.0;

    private static final double METERS_PER_DEGREE_LAT = 111_320.0;
    private static final double METERS_PER_DEGREE_LNG = 76_700.0;

    private CoordinateConverter() {}

    public static double latToStatePlaneY(double lat) {
        return REF_STATE_PLANE_Y + (lat - REF_LAT) * METERS_PER_DEGREE_LAT;
    }

    public static double lngToStatePlaneX(double lng) {
        return REF_STATE_PLANE_X + (lng - REF_LNG) * METERS_PER_DEGREE_LNG;
    }

    public static double statePlaneYToLat(double statePlaneY) {
        return REF_LAT + (statePlaneY - REF_STATE_PLANE_Y) / METERS_PER_DEGREE_LAT;
    }

    public static double statePlaneXToLng(double statePlaneX) {
        return REF_LNG + (statePlaneX - REF_STATE_PLANE_X) / METERS_PER_DEGREE_LNG;
    }

    /** Convert a WGS84 bounding box to State Plane extents (minX, minY, maxX, maxY). */
    public static double[] wgs84BBoxToStatePlane(double westLng, double southLat, double eastLng, double northLat) {
        double x1 = lngToStatePlaneX(westLng);
        double x2 = lngToStatePlaneX(eastLng);
        double y1 = latToStatePlaneY(southLat);
        double y2 = latToStatePlaneY(northLat);
        return new double[] {
            Math.min(x1, x2),
            Math.min(y1, y2),
            Math.max(x1, x2),
            Math.max(y1, y2)
        };
    }

    public static boolean isPlausibleWgs84(double lat, double lng) {
        return lat >= -90 && lat <= 90 && lng >= -180 && lng <= 180;
    }

    public static boolean isSeattleish(double lat, double lng) {
        return lat >= 47.0 && lat <= 48.0 && lng >= -123.0 && lng <= -121.5;
    }
}
