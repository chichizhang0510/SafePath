package com.safepathjdbc.api.filter;

import com.safepathjdbc.api.JsonResponses;
import com.safepathjdbc.config.AppConfig;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Optional;

/**
 * Protects admin and ETL mutation endpoints with a shared API key.
 * Header: X-API-Key (or Authorization: Bearer &lt;key&gt;).
 */
@WebFilter(urlPatterns = {"/api/admin/*", "/etl/*"})
public class AdminApiKeyFilter extends HttpFilter {

    public static final String HEADER = "X-API-Key";

    @Override
    protected void doFilter(HttpServletRequest req, HttpServletResponse resp, FilterChain chain)
        throws IOException, ServletException {

        AppConfig cfg = AppConfig.get();
        Optional<String> expected = cfg.adminApiKey();

        if (expected.isEmpty()) {
            if (cfg.isProduction()) {
                JsonResponses.writeError(resp, HttpServletResponse.SC_SERVICE_UNAVAILABLE,
                    "Admin API key is not configured");
                return;
            }
            // Local/dev: allow when unset, but log once per request at debug via response header hint
            chain.doFilter(req, resp);
            return;
        }

        String provided = extractKey(req);
        if (provided == null || !constantTimeEquals(provided, expected.get())) {
            JsonResponses.writeError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Unauthorized");
            return;
        }
        chain.doFilter(req, resp);
    }

    private static String extractKey(HttpServletRequest req) {
        String header = req.getHeader(HEADER);
        if (header != null && !header.isBlank()) {
            return header.trim();
        }
        String auth = req.getHeader("Authorization");
        if (auth != null && auth.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return auth.substring(7).trim();
        }
        return null;
    }

    private static boolean constantTimeEquals(String a, String b) {
        byte[] x = a.getBytes(StandardCharsets.UTF_8);
        byte[] y = b.getBytes(StandardCharsets.UTF_8);
        if (x.length != y.length) {
            // still compare to reduce timing oracle on length slightly
            return MessageDigest.isEqual(x, x) && false;
        }
        return MessageDigest.isEqual(x, y);
    }
}
