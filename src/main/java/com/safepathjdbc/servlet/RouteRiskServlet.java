package com.safepathjdbc.servlet;

import com.safepathjdbc.dto.GoogleRouteRequest;
import com.safepathjdbc.dto.RouteRiskResponse;
import com.safepathjdbc.service.RouteRiskServiceJdbc;
import com.safepathjdbc.util.ApiErrors;
import com.safepathjdbc.util.InputValidator;
import com.safepathjdbc.util.JsonSupport;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;

/**
 * POST /route-risk
 * POST /api/routes/risk  (alias)
 */
@WebServlet(urlPatterns = {"/route-risk", "/api/routes/risk"})
public class RouteRiskServlet extends HttpServlet {

    private final RouteRiskServiceJdbc service = new RouteRiskServiceJdbc();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json;charset=UTF-8");

        try (BufferedReader reader = new BufferedReader(
            new InputStreamReader(req.getInputStream(), StandardCharsets.UTF_8))) {

            String body = readBody(reader);
            GoogleRouteRequest request;
            try {
                request = JsonSupport.gson().fromJson(body, GoogleRouteRequest.class);
            } catch (Exception e) {
                ApiErrors.badRequest(resp, "Invalid request body");
                return;
            }
            if (request == null || request.getRoutes() == null) {
                ApiErrors.badRequest(resp, "Invalid request body");
                return;
            }
            if (request.getRoutes().size() > InputValidator.MAX_ROUTE_COUNT) {
                ApiErrors.badRequest(resp, "Too many routes");
                return;
            }

            RouteRiskResponse result = service.analyzeRoutes(request);
            resp.getWriter().write(JsonSupport.gson().toJson(result));
        } catch (IllegalArgumentException e) {
            ApiErrors.badRequest(resp, e.getMessage());
        } catch (SQLException e) {
            ApiErrors.serverError(resp, "Unable to score routes", e);
        } catch (Exception e) {
            ApiErrors.serverError(resp, "Unable to score routes", e);
        }
    }

    private static String readBody(BufferedReader reader) throws IOException {
        StringBuilder sb = new StringBuilder();
        char[] buf = new char[4096];
        int n;
        while ((n = reader.read(buf)) >= 0) {
            sb.append(buf, 0, n);
            if (sb.length() > InputValidator.MAX_BODY_CHARS) {
                throw new IllegalArgumentException("Request body too large");
            }
        }
        return sb.toString();
    }
}
