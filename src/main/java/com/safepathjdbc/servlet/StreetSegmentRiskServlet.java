package com.safepathjdbc.servlet;

import com.safepathjdbc.api.JsonResponses;
import com.safepathjdbc.dto.StreetSegmentRiskDto;
import com.safepathjdbc.service.SafetyRecommendationServiceJdbc;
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
 * GET /api/safety/segments?west=&south=&east=&north=  (WGS84 degrees)
 */
@WebServlet(urlPatterns = "/api/safety/segments/*")
public class StreetSegmentRiskServlet extends HttpServlet {

    private final SafetyRecommendationServiceJdbc service = new SafetyRecommendationServiceJdbc();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String pathInfo = req.getPathInfo();

        try {
            if (pathInfo != null && pathInfo.length() > 1) {
                String unitid = pathInfo.substring(1);
                StreetSegmentRiskDto dto = service.getRiskBySegment(unitid);
                if (dto == null) {
                    JsonResponses.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Segment not found");
                } else {
                    JsonResponses.writeJson(resp, HttpServletResponse.SC_OK, dto);
                }
            } else {
                double west = Double.parseDouble(req.getParameter("west"));
                double south = Double.parseDouble(req.getParameter("south"));
                double east = Double.parseDouble(req.getParameter("east"));
                double north = Double.parseDouble(req.getParameter("north"));

                List<StreetSegmentRiskDto> list = service.getRisksByBoundingBox(west, south, east, north);
                JsonResponses.writeJson(resp, HttpServletResponse.SC_OK, list);
            }
        } catch (NumberFormatException | NullPointerException e) {
            JsonResponses.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid coordinates");
        } catch (IllegalArgumentException e) {
            JsonResponses.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } catch (SQLException e) {
            JsonResponses.writeServerError(resp, "Database error", e);
        } catch (Exception e) {
            JsonResponses.writeServerError(resp, "Server error", e);
        }
    }
}
