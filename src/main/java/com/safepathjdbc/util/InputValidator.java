package com.safepathjdbc.util;

/**
 * Shared request validation for coordinates, identifiers, and string bounds.
 */
public final class InputValidator {
    public static final int MAX_STRING = 255;
    public static final int MAX_TEXT = 2000;
    public static final int MAX_ROUTE_COUNT = 5;
    public static final int MAX_STEPS_PER_ROUTE = 200;
    public static final int MAX_POLYLINE_POINTS = 4000;
    public static final int MAX_BODY_CHARS = 1_000_000;
    public static final int MAX_LIMIT = 500;
    public static final int MAX_RADIUS_M = 50_000;

    private InputValidator() {}

    public static boolean isValidLatitude(Double lat) {
        return lat != null && !lat.isNaN() && lat >= -90.0 && lat <= 90.0;
    }

    public static boolean isValidLongitude(Double lon) {
        return lon != null && !lon.isNaN() && lon >= -180.0 && lon <= 180.0;
    }

    public static boolean isValidLatitude(double lat) {
        return !Double.isNaN(lat) && lat >= -90.0 && lat <= 90.0;
    }

    public static boolean isValidLongitude(double lon) {
        return !Double.isNaN(lon) && lon >= -180.0 && lon <= 180.0;
    }

    public static String requireBounded(String value, String field, int maxLen) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLen) {
            throw new IllegalArgumentException(field + " exceeds " + maxLen + " characters");
        }
        return trimmed;
    }

    public static String optionalBounded(String value, int maxLen) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLen) {
            throw new IllegalArgumentException("Value exceeds " + maxLen + " characters");
        }
        return trimmed;
    }

    public static int clampLimit(Integer limit, int defaultValue) {
        if (limit == null || limit <= 0) {
            return defaultValue;
        }
        return Math.min(limit, MAX_LIMIT);
    }

    public static boolean isSafeIdentifier(String value, int maxLen) {
        if (value == null || value.isBlank() || value.length() > maxLen) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (!(Character.isLetterOrDigit(c) || c == '-' || c == '_' || c == '.')) {
                return false;
            }
        }
        return true;
    }
}
