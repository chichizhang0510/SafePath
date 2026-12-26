package com.safepathjdbc.web;

import java.util.regex.Pattern;

/**
 * Shared input validation for API boundaries.
 */
public final class InputValidators {

    private static final Pattern EMAIL = Pattern.compile(
        "^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    private InputValidators() {}

    public static boolean isValidEmail(String email) {
        return email != null && EMAIL.matcher(email.trim()).matches() && email.length() <= 255;
    }

    public static boolean isValidLatitude(double lat) {
        return lat >= -90.0 && lat <= 90.0;
    }

    public static boolean isValidLongitude(double lon) {
        return lon >= -180.0 && lon <= 180.0;
    }

    public static boolean isValidBoundingBox(double west, double south, double east, double north) {
        return isValidLongitude(west) && isValidLongitude(east)
            && isValidLatitude(south) && isValidLatitude(north)
            && east >= west && north >= south;
    }

    public static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    public static String requireNonBlank(String value, String fieldName) {
        if (isBlank(value)) {
            throw new IllegalArgumentException(fieldName + " is required");
        }
        return value.trim();
    }
}
