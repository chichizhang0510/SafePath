package com.safepathjdbc.util;

/**
 * Convert between WGS84 (lat/lng) and NAD83 / Washington North (EPSG:2285),
 * which stores Seattle street midpoints in US survey feet.
 *
 * Uses a Lambert Conformal Conic 2SP implementation on GRS80. Round-trip
 * error in the Seattle area is well under one meter.
 */
public final class CoordinateConverter {

    private static final double A = 6378137.0;
    private static final double F = 1.0 / 298.257222101;
    private static final double E2 = F * (2.0 - F);
    private static final double E = Math.sqrt(E2);

    private static final double LAT1 = Math.toRadians(48.73333333333333);
    private static final double LAT2 = Math.toRadians(47.5);
    private static final double LAT0 = Math.toRadians(47.0);
    private static final double LON0 = Math.toRadians(-120.83333333333333);

    private static final double US_SURVEY_FOOT = 1200.0 / 3937.0;
    private static final double FALSE_EASTING_M = 500000.0001016001;
    private static final double FALSE_NORTHING_M = 0.0;

    private static final double N;
    private static final double F_PARAM;
    private static final double RHO0;

    static {
        double m1 = m(LAT1);
        double m2 = m(LAT2);
        double t1 = t(LAT1);
        double t2 = t(LAT2);
        double t0 = t(LAT0);
        N = Math.log(m1 / m2) / Math.log(t1 / t2);
        F_PARAM = m1 / (N * Math.pow(t1, N));
        RHO0 = A * F_PARAM * Math.pow(t0, N);
    }

    private CoordinateConverter() {}

    public static double latToStatePlaneY(double lat) {
        return wgs84ToStatePlane(lat, 0.0)[1];
    }

    public static double lngToStatePlaneX(double lng) {
        return wgs84ToStatePlane(0.0, lng)[0];
    }

    public static double[] wgs84ToStatePlane(double latDeg, double lonDeg) {
        double lat = Math.toRadians(latDeg);
        double lon = Math.toRadians(lonDeg);
        double rho = A * F_PARAM * Math.pow(t(lat), N);
        double theta = N * (lon - LON0);
        double xM = FALSE_EASTING_M + rho * Math.sin(theta);
        double yM = FALSE_NORTHING_M + RHO0 - rho * Math.cos(theta);
        return new double[] { xM / US_SURVEY_FOOT, yM / US_SURVEY_FOOT };
    }

    public static double[] statePlaneToWgs84(double xFeet, double yFeet) {
        double x = xFeet * US_SURVEY_FOOT - FALSE_EASTING_M;
        double y = yFeet * US_SURVEY_FOOT - FALSE_NORTHING_M;
        double rho = Math.copySign(Math.hypot(x, RHO0 - y), N);
        double t = Math.pow(rho / (A * F_PARAM), 1.0 / N);
        double theta = Math.atan2(x, RHO0 - y);
        double lon = theta / N + LON0;
        double lat = invertLat(t);
        return new double[] { Math.toDegrees(lat), Math.toDegrees(lon) };
    }

    public static double statePlaneYToLat(double statePlaneY) {
        return statePlaneToWgs84(lngToStatePlaneX(-122.33), statePlaneY)[0];
    }

    public static double statePlaneXToLng(double statePlaneX) {
        return statePlaneToWgs84(statePlaneX, latToStatePlaneY(47.61))[1];
    }

    public static boolean looksLikeWgs84(double xOrLon, double yOrLat) {
        return Math.abs(yOrLat) <= 90.0 && Math.abs(xOrLon) <= 180.0;
    }

    public static double distanceFeet(double x1, double y1, double x2, double y2) {
        return Math.hypot(x1 - x2, y1 - y2);
    }

    private static double m(double lat) {
        double sin = Math.sin(lat);
        return Math.cos(lat) / Math.sqrt(1.0 - E2 * sin * sin);
    }

    private static double t(double lat) {
        double sin = Math.sin(lat);
        double factor = Math.pow((1.0 - E * sin) / (1.0 + E * sin), E / 2.0);
        return Math.tan(Math.PI / 4.0 - lat / 2.0) / factor;
    }

    private static double invertLat(double t) {
        double lat = Math.PI / 2.0 - 2.0 * Math.atan(t);
        for (int i = 0; i < 12; i++) {
            double sin = Math.sin(lat);
            double next = Math.PI / 2.0 - 2.0 * Math.atan(t * Math.pow((1.0 - E * sin) / (1.0 + E * sin), E / 2.0));
            if (Math.abs(next - lat) < 1e-14) {
                return next;
            }
            lat = next;
        }
        return lat;
    }
}
