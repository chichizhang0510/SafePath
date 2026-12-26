package com.safepathjdbc.util;

import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * JSON error responses that never leak stack traces or SQL internals.
 */
public final class ApiErrors {
    private static final Logger LOG = Logger.getLogger(ApiErrors.class.getName());

    private ApiErrors() {}

    public static void write(HttpServletResponse resp, int status, String message) throws IOException {
        resp.setStatus(status);
        resp.setContentType("application/json;charset=UTF-8");
        resp.getWriter().write("{\"error\":\"" + escapeJson(message) + "\"}");
    }

    public static void badRequest(HttpServletResponse resp, String message) throws IOException {
        write(resp, HttpServletResponse.SC_BAD_REQUEST, message);
    }

    public static void serverError(HttpServletResponse resp, String publicMessage, Exception e) throws IOException {
        LOG.log(Level.SEVERE, publicMessage, e);
        write(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, publicMessage);
    }

    public static String escapeJson(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\b", "\\b")
            .replace("\f", "\\f")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t");
    }
}
