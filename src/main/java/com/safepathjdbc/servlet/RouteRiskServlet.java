package com.safepathjdbc.servlet;

import com.safepathjdbc.config.AppContext;
import com.safepathjdbc.dto.GoogleRouteRequest;
import com.safepathjdbc.dto.RouteRiskResponse;
import com.safepathjdbc.service.RouteRiskServiceJdbc;
import com.safepathjdbc.web.JsonResponses;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * POST /route-risk — score Google Directions routes by street-segment risk.
 */
@WebServlet(urlPatterns = "/route-risk")
public class RouteRiskServlet extends HttpServlet {

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        try (BufferedReader reader = new BufferedReader(
            new InputStreamReader(req.getInputStream(), StandardCharsets.UTF_8))) {

            GoogleRouteRequest request = JsonResponses.GSON.fromJson(reader, GoogleRouteRequest.class);
            if (request == null || request.getRoutes() == null) {
                JsonResponses.writeBadRequest(resp, "Invalid request body");
                return;
            }
            if (request.getRoutes().size() > 10) {
                JsonResponses.writeBadRequest(resp, "Too many routes (max 10)");
                return;
            }

            RouteRiskServiceJdbc service = AppContext.from(getServletContext()).routeRiskService();
            RouteRiskResponse result = service.analyzeRoutes(request);
            JsonResponses.writeJson(resp, HttpServletResponse.SC_OK, result);
        } catch (IllegalArgumentException e) {
            JsonResponses.writeBadRequest(resp, e.getMessage());
        } catch (Exception e) {
            JsonResponses.writeServerError(resp, "Failed to analyze route risk", e);
        }
    }
}
