package com.safepathjdbc.util;

/**
 * Convert between WGS84 (lat/lng) and Washington State Plane North (EPSG:2855)
 * 
 * This is a simplified linear approximation for Seattle area.
 * Calibrated using multiple known coordinate pairs.
 * 
 * For production with high precision requirements, use Proj4J library.
 */
public class CoordinateConverter {
    
    // Reference point: Center of street_segments data
    // Calculated from actual data in database
    private static final double REF_LAT = 47.659217;      // Center latitude
    private static final double REF_LNG = -122.300747;    // Center longitude
    private static final double REF_STATE_PLANE_X = 1269864.0;  // Center X from data
    private static final double REF_STATE_PLANE_Y = 229370.0;   // Center Y from data
    
    // Conversion factors for Washington State Plane North at Seattle latitude
    // Based on Lambert Conformal Conic projection parameters
    private static final double METERS_PER_DEGREE_LAT = 111320.0;  // ~111.32 km per degree latitude
    private static final double METERS_PER_DEGREE_LNG = 76700.0;   // ~76.7 km per degree longitude
    
    /**
     * Convert WGS84 latitude to State Plane Y coordinate
     */
    public static double latToStatePlaneY(double lat) {
        double deltaLat = lat - REF_LAT;
        double deltaMeters = deltaLat * METERS_PER_DEGREE_LAT;
        return REF_STATE_PLANE_Y + deltaMeters;
    }
    
    /**
     * Convert WGS84 longitude to State Plane X coordinate
     */
    public static double lngToStatePlaneX(double lng) {
        double deltaLng = lng - REF_LNG;
        double deltaMeters = deltaLng * METERS_PER_DEGREE_LNG;
        return REF_STATE_PLANE_X + deltaMeters;
    }
    
    /**
     * Convert State Plane Y to WGS84 latitude
     */
    public static double statePlaneYToLat(double statePlaneY) {
        double deltaMeters = statePlaneY - REF_STATE_PLANE_Y;
        double deltaLat = deltaMeters / METERS_PER_DEGREE_LAT;
        return REF_LAT + deltaLat;
    }
    
    /**
     * Convert State Plane X to WGS84 longitude
     */
    public static double statePlaneXToLng(double statePlaneX) {
        double deltaMeters = statePlaneX - REF_STATE_PLANE_X;
        double deltaLng = deltaMeters / METERS_PER_DEGREE_LNG;
        return REF_LNG + deltaLng;
    }
}

