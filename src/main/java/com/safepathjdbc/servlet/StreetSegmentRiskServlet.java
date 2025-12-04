package com.safepathjdbc.servlet;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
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
 * JDBC version of street segment risk API.
 *
 *  GET /api/safety/segments/{unitid}
 *  GET /api/safety/segments?west=...&south=...&east=...&north=...
 */
@WebServlet(urlPatterns = "/api/safety/segments/*")
public class StreetSegmentRiskServlet extends HttpServlet {

    private final SafetyRecommendationServiceJdbc service = new SafetyRecommendationServiceJdbc();
    private final Gson gson = new GsonBuilder().create();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json;charset=UTF-8");

        String pathInfo = req.getPathInfo(); // may be null, or like "/SEG001"

        try {
            if (pathInfo != null && pathInfo.length() > 1) {
                // /api/safety/segments/{unitid}
                String unitid = pathInfo.substring(1);
                StreetSegmentRiskDto dto = service.getRiskBySegment(unitid);
                if (dto == null) {
                    resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                    resp.getWriter().write("{\"error\":\"Segment not found\"}");
                } else {
                    resp.getWriter().write(gson.toJson(dto));
                }
            } else {
                // /api/safety/segments?west=...&south=...&east=...&north=...
                double west = Double.parseDouble(req.getParameter("west"));
                double south = Double.parseDouble(req.getParameter("south"));
                double east = Double.parseDouble(req.getParameter("east"));
                double north = Double.parseDouble(req.getParameter("north"));

                List<StreetSegmentRiskDto> list = service.getRisksByBoundingBox(west, south, east, north);
                resp.getWriter().write(gson.toJson(list));
            }
        } catch (NumberFormatException e) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            resp.getWriter().write("{\"error\":\"Invalid coordinates\"}");
        } catch (IllegalArgumentException e) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            resp.getWriter().write("{\"error\":\"" + e.getMessage() + "\"}");
        } catch (SQLException e) {
            e.printStackTrace();
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write("{\"error\":\"Database error: " + e.getMessage() + "\"}");
        } catch (Exception e) {
            e.printStackTrace();
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write("{\"error\":\"Server error: " + e.getMessage() + "\"}");
        }
    }
}


