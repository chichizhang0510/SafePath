package com.safepathjdbc.util;

import jakarta.servlet.http.HttpServletRequest;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Browser CSRF checks and constant-time secret comparison.
 */
public final class RequestGuard {
    private RequestGuard() {}

    public static boolean isStateChanging(String method) {
        if (method == null) {
            return false;
        }
        return switch (method.toUpperCase()) {
            case "POST", "PUT", "PATCH", "DELETE" -> true;
            default -> false;
        };
    }

    /**
     * Allow non-browser clients that omit Origin/Referer. Reject mismatched
     * browser origins, including the literal Origin value "null".
     */
    public static boolean allowsBrowserOrigin(HttpServletRequest req) {
        String origin = req.getHeader("Origin");
        if (origin != null && !origin.isBlank()) {
            return originMatches(origin, req);
        }
        String referer = req.getHeader("Referer");
        if (referer != null && !referer.isBlank()) {
            return originMatches(referer, req);
        }
        return true;
    }

    public static boolean originMatches(String originOrUrl, HttpServletRequest req) {
        if (originOrUrl == null || originOrUrl.isBlank() || "null".equalsIgnoreCase(originOrUrl.trim())) {
            return false;
        }
        try {
            URI uri = URI.create(originOrUrl.trim());
            String host = uri.getHost();
            if (host == null || host.isBlank()) {
                return false;
            }
            if (!host.equalsIgnoreCase(req.getServerName())) {
                return false;
            }
            int originPort = uri.getPort();
            if (originPort < 0) {
                originPort = "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
            }
            return originPort == req.getServerPort();
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean secretsEqual(String expected, String provided) {
        if (expected == null || provided == null) {
            return false;
        }
        byte[] left = expected.getBytes(StandardCharsets.UTF_8);
        byte[] right = provided.getBytes(StandardCharsets.UTF_8);
        if (left.length != right.length) {
            MessageDigest.isEqual(left, left);
            return false;
        }
        return MessageDigest.isEqual(left, right);
    }
}
