package com.safepathjdbc.servlet;

import com.safepathjdbc.config.AppContext;
import com.safepathjdbc.dto.StreetSegmentRiskDto;
import com.safepathjdbc.service.SafetyRecommendationServiceJdbc;
import com.safepathjdbc.web.JsonResponses;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;

/**
 * GET /api/safety/segments/{unitid}
 * GET /api/safety/segments?west=&south=&east=&north=
 */
@WebServlet(urlPatterns = "/api/safety/segments/*")
public class StreetSegmentRiskServlet extends HttpServlet {

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        SafetyRecommendationServiceJdbc service =
            AppContext.from(getServletContext()).safetyRecommendationService();
        String pathInfo = req.getPathInfo();

        try {
            if (pathInfo != null && pathInfo.length() > 1) {
                StreetSegmentRiskDto dto = service.getRiskBySegment(pathInfo.substring(1));
                if (dto == null) {
                    JsonResponses.writeNotFound(resp, "Segment not found");
                } else {
                    JsonResponses.writeJson(resp, HttpServletResponse.SC_OK, dto);
                }
                return;
            }

            String westP = req.getParameter("west");
            String southP = req.getParameter("south");
            String eastP = req.getParameter("east");
            String northP = req.getParameter("north");
            if (westP == null || southP == null || eastP == null || northP == null) {
                JsonResponses.writeBadRequest(resp, "Bounding box parameters west,south,east,north are required");
                return;
            }

            double west = Double.parseDouble(westP);
            double south = Double.parseDouble(southP);
            double east = Double.parseDouble(eastP);
            double north = Double.parseDouble(northP);

            List<StreetSegmentRiskDto> list = service.getRisksByBoundingBox(west, south, east, north);
            JsonResponses.writeJson(resp, HttpServletResponse.SC_OK, list);
        } catch (NumberFormatException e) {
            JsonResponses.writeBadRequest(resp, "Invalid coordinates");
        } catch (IllegalArgumentException e) {
            JsonResponses.writeBadRequest(resp, e.getMessage());
        } catch (SQLException e) {
            JsonResponses.writeServerError(resp, "Failed to query segment risk", e);
        } catch (Exception e) {
            JsonResponses.writeServerError(resp, "Unexpected server error", e);
        }
    }
}
