package com.safepathjdbc.servlet;

import com.safepathjdbc.util.AppConfig;
import com.safepathjdbc.util.RequestGuard;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

/**
 * Adds baseline browser security headers, rejects cross-origin state changes,
 * and optionally enforces an admin token on administrative and ETL endpoints.
 */
@WebFilter("/*")
public class SecurityHeadersFilter implements Filter {

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;

        resp.setHeader("X-Content-Type-Options", "nosniff");
        resp.setHeader("X-Frame-Options", "DENY");
        resp.setHeader("Referrer-Policy", "no-referrer");
        resp.setHeader("Permissions-Policy", "geolocation=(self)");
        resp.setHeader("Content-Security-Policy",
            "default-src 'self'; "
                + "script-src 'self' 'unsafe-inline' https://maps.googleapis.com https://maps.gstatic.com; "
                + "style-src 'self' 'unsafe-inline' https://fonts.googleapis.com; "
                + "img-src 'self' data: https://maps.gstatic.com https://maps.googleapis.com; "
                + "connect-src 'self' https://maps.googleapis.com; "
                + "font-src 'self' https://fonts.gstatic.com; "
                + "frame-ancestors 'none'");

        if (RequestGuard.isStateChanging(req.getMethod()) && !RequestGuard.allowsBrowserOrigin(req)) {
            resp.setStatus(HttpServletResponse.SC_FORBIDDEN);
            resp.setContentType("application/json;charset=UTF-8");
            resp.getWriter().write("{\"error\":\"Cross-origin request blocked\"}");
            return;
        }

        String path = req.getRequestURI();
        String context = req.getContextPath() == null ? "" : req.getContextPath();
        String relative = path.startsWith(context) ? path.substring(context.length()) : path;
        if (requiresAdminToken(relative) && !adminAllowed(req)) {
            resp.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            resp.setContentType("application/json;charset=UTF-8");
            resp.getWriter().write("{\"error\":\"Admin token required\"}");
            return;
        }

        chain.doFilter(request, response);
    }

    private static boolean requiresAdminToken(String path) {
        return path.startsWith("/api/admin/") || path.startsWith("/etl/");
    }

    private static boolean adminAllowed(HttpServletRequest req) {
        String expected = AppConfig.adminToken();
        if (expected == null || expected.isBlank()) {
            return true;
        }
        String provided = req.getHeader("X-Admin-Token");
        return RequestGuard.secretsEqual(expected, provided);
    }
}
