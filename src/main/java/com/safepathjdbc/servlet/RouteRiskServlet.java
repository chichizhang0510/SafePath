package com.safepathjdbc.servlet;

import com.safepathjdbc.api.JsonResponses;
import com.safepathjdbc.dto.GoogleRouteRequest;
import com.safepathjdbc.dto.RouteRiskResponse;
import com.safepathjdbc.service.RouteRiskServiceJdbc;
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
 * POST /route-risk — score Google Directions routes for safety risk.
 */
@WebServlet(urlPatterns = "/route-risk")
public class RouteRiskServlet extends HttpServlet {

    private final RouteRiskServiceJdbc service = new RouteRiskServiceJdbc();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        try (BufferedReader reader = new BufferedReader(
            new InputStreamReader(req.getInputStream(), StandardCharsets.UTF_8))) {

            GoogleRouteRequest request = JsonResponses.GSON.fromJson(reader, GoogleRouteRequest.class);
            if (request == null || request.getRoutes() == null) {
                JsonResponses.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid request body");
                return;
            }

            RouteRiskResponse result = service.analyzeRoutes(request);
            JsonResponses.writeJson(resp, HttpServletResponse.SC_OK, result);
        } catch (IllegalArgumentException e) {
            JsonResponses.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } catch (SQLException e) {
            JsonResponses.writeServerError(resp, "Database error", e);
        } catch (Exception e) {
            JsonResponses.writeServerError(resp, "Server error", e);
        }
    }
}
