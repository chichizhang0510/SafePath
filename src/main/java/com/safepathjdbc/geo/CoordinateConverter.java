package com.safepathjdbc.geo;

/**
 * Convert between WGS84 (lat/lng) and Washington State Plane North-style
 * coordinates used in Seattle street segment GIS midpoints.
 *
 * <p>This is a calibrated linear approximation for the Seattle metro area,
 * not a full Lambert Conformal Conic (Proj4) transform. Suitable for
 * nearest-neighbor within a few kilometers of the calibration center.
 * For survey-grade accuracy, adopt Proj4J / EPSG:2855.
 *
 * <p>Note: source GIS midpoints in this project are in US survey feet
 * (values ~1.2e6), so search radii should be expressed in the same units.
 */
public final class CoordinateConverter {

    private CoordinateConverter() {}

    /** Center of street_segments data (Seattle). */
    public static final double REF_LAT = 47.659217;
    public static final double REF_LNG = -122.300747;
    public static final double REF_STATE_PLANE_X = 1_269_864.0;
    public static final double REF_STATE_PLANE_Y = 229_370.0;

    /** Approx meters per degree at Seattle latitude — used only for WGS84 deltas. */
    private static final double METERS_PER_DEGREE_LAT = 111_320.0;
    private static final double METERS_PER_DEGREE_LNG = 76_700.0;

    /**
     * Feet-per-meter scale so State Plane feet stay consistent with meter-based
     * degree factors when converting WGS84 deltas into the GIS midpoint space.
     */
    private static final double FEET_PER_METER = 3.280833333;

    public static double latToStatePlaneY(double lat) {
        double deltaMeters = (lat - REF_LAT) * METERS_PER_DEGREE_LAT;
        return REF_STATE_PLANE_Y + deltaMeters * FEET_PER_METER;
    }

    public static double lngToStatePlaneX(double lng) {
        double deltaMeters = (lng - REF_LNG) * METERS_PER_DEGREE_LNG;
        return REF_STATE_PLANE_X + deltaMeters * FEET_PER_METER;
    }

    public static double statePlaneYToLat(double statePlaneY) {
        double deltaMeters = (statePlaneY - REF_STATE_PLANE_Y) / FEET_PER_METER;
        return REF_LAT + deltaMeters / METERS_PER_DEGREE_LAT;
    }

    public static double statePlaneXToLng(double statePlaneX) {
        double deltaMeters = (statePlaneX - REF_STATE_PLANE_X) / FEET_PER_METER;
        return REF_LNG + deltaMeters / METERS_PER_DEGREE_LNG;
    }

    public static double[] toStatePlane(double lat, double lng) {
        return new double[]{lngToStatePlaneX(lng), latToStatePlaneY(lat)};
    }
}
