package com.safepathjdbc.servlet;

import com.safepathjdbc.dto.StreetSegmentRiskDto;
import com.safepathjdbc.service.SafetyRecommendationServiceJdbc;
import com.safepathjdbc.util.ApiErrors;
import com.safepathjdbc.util.InputValidator;
import com.safepathjdbc.util.JsonSupport;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;
import java.util.List;

@WebServlet(urlPatterns = "/api/safety/segments/*")
public class StreetSegmentRiskServlet extends HttpServlet {

    private final SafetyRecommendationServiceJdbc service = new SafetyRecommendationServiceJdbc();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json;charset=UTF-8");
        String pathInfo = req.getPathInfo();

        try {
            if (pathInfo != null && pathInfo.length() > 1) {
                String unitid = pathInfo.substring(1);
                if (!InputValidator.isSafeIdentifier(unitid, 50)) {
                    ApiErrors.badRequest(resp, "Invalid segment id");
                    return;
                }
                StreetSegmentRiskDto dto = service.getRiskBySegment(unitid);
                if (dto == null) {
                    ApiErrors.write(resp, HttpServletResponse.SC_NOT_FOUND, "Segment not found");
                } else {
                    resp.getWriter().write(JsonSupport.gson().toJson(dto));
                }
            } else {
                if (req.getParameter("west") == null || req.getParameter("south") == null
                        || req.getParameter("east") == null || req.getParameter("north") == null) {
                    ApiErrors.badRequest(resp, "west, south, east, and north are required");
                    return;
                }
                double west = Double.parseDouble(req.getParameter("west"));
                double south = Double.parseDouble(req.getParameter("south"));
                double east = Double.parseDouble(req.getParameter("east"));
                double north = Double.parseDouble(req.getParameter("north"));

                List<StreetSegmentRiskDto> list = service.getRisksByBoundingBox(west, south, east, north);
                resp.getWriter().write(JsonSupport.gson().toJson(list));
            }
        } catch (NumberFormatException e) {
            ApiErrors.badRequest(resp, "Invalid coordinates");
        } catch (IllegalArgumentException e) {
            ApiErrors.badRequest(resp, e.getMessage());
        } catch (SQLException e) {
            ApiErrors.serverError(resp, "Unable to load segment risk", e);
        } catch (Exception e) {
            ApiErrors.serverError(resp, "Unable to load segment risk", e);
        }
    }
}
