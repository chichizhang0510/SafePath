package com.safepathjdbc.web;

import com.safepathjdbc.config.AppConfig;
import com.safepathjdbc.config.AppContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

/**
 * Minimal admin gate for mutating / admin endpoints.
 * When {@code safepath.admin.token} is empty, access is allowed (dev mode)
 * but a warning is logged at startup. When configured, require header
 * {@code X-SafePath-Admin-Token: <token>}.
 */
public final class AdminAuth {

    public static final String HEADER = "X-SafePath-Admin-Token";

    private AdminAuth() {}

    public static boolean requireAdmin(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        AppContext ctx = AppContext.from(req.getServletContext());
        AppConfig config = ctx.config();
        if (!config.isAdminTokenConfigured()) {
            return true;
        }
        String provided = req.getHeader(HEADER);
        if (provided != null && provided.equals(config.adminToken())) {
            return true;
        }
        JsonResponses.writeUnauthorized(resp);
        return false;
    }
}
