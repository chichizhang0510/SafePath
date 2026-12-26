package com.safepathjdbc.servlet;

import com.safepathjdbc.api.JsonResponses;
import com.safepathjdbc.dao.CrimeReportDao;
import com.safepathjdbc.dto.CrimeReportDto;
import com.safepathjdbc.dto.CreateCrimeReportRequest;
import com.safepathjdbc.model.CrimeReport;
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
import java.util.ArrayList;
import java.util.List;

/**
 * REST endpoints for crime reports.
 *
 * GET/POST /api/crime-reports
 * GET/DELETE /api/crime-reports/{id}
 */
@WebServlet(urlPatterns = "/api/crime-reports/*")
public class ApiCrimeReportServlet extends HttpServlet {

    private final CrimeReportDao dao = new CrimeReportDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String path = req.getPathInfo();
        try {
            if (path == null || "/".equals(path)) {
                List<CrimeReport> list = dao.findAll();
                List<CrimeReportDto> dtoList = new ArrayList<>(list.size());
                for (CrimeReport c : list) {
                    dtoList.add(toDto(c));
                }
                JsonResponses.writeJson(resp, HttpServletResponse.SC_OK, dtoList);
            } else {
                String id = path.substring(1);
                CrimeReport c = dao.findById(id);
                if (c == null) {
                    JsonResponses.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Crime report not found");
                    return;
                }
                JsonResponses.writeJson(resp, HttpServletResponse.SC_OK, toDto(c));
            }
        } catch (SQLException e) {
            JsonResponses.writeServerError(resp, "Database error", e);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        try (BufferedReader reader = new BufferedReader(
            new InputStreamReader(req.getInputStream(), StandardCharsets.UTF_8))) {

            CreateCrimeReportRequest body = JsonResponses.GSON.fromJson(reader, CreateCrimeReportRequest.class);
            if (body == null || body.getReportNumber() == null || body.getReportNumber().isBlank()) {
                JsonResponses.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "reportNumber is required");
                return;
            }

            CrimeReport c = new CrimeReport();
            c.setReportNumber(body.getReportNumber().trim());
            c.setReportDatetime(body.getReportDatetime());
            c.setPrecinct(body.getPrecinct());
            c.setSector(body.getSector());
            c.setBeat(body.getBeat());
            c.setMcppNeighborhood(body.getMcppNeighborhood());
            c.setBlurredAddress(body.getBlurredAddress());
            c.setBlurredLatitude(body.getBlurredLatitude());
            c.setBlurredLongitude(body.getBlurredLongitude());

            CrimeReport saved = dao.create(c);
            resp.setHeader("Location", "/api/crime-reports/" + saved.getReportNumber());
            JsonResponses.writeJson(resp, HttpServletResponse.SC_CREATED, toDto(saved));
        } catch (SQLException e) {
            JsonResponses.writeServerError(resp, "Database error", e);
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String path = req.getPathInfo();
        if (path == null || path.length() <= 1) {
            JsonResponses.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Report id is required");
            return;
        }
        String id = path.substring(1);
        try {
            boolean deleted = dao.delete(id);
            if (!deleted) {
                JsonResponses.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Crime report not found");
            } else {
                resp.setStatus(HttpServletResponse.SC_NO_CONTENT);
            }
        } catch (SQLException e) {
            JsonResponses.writeServerError(resp, "Database error", e);
        }
    }

    private static CrimeReportDto toDto(CrimeReport c) {
        CrimeReportDto d = new CrimeReportDto();
        d.setReportNumber(c.getReportNumber());
        d.setReportDatetime(c.getReportDatetime());
        d.setPrecinct(c.getPrecinct());
        d.setSector(c.getSector());
        d.setBeat(c.getBeat());
        d.setMcppNeighborhood(c.getMcppNeighborhood());
        d.setBlurredAddress(c.getBlurredAddress());
        d.setBlurredLatitude(c.getBlurredLatitude());
        d.setBlurredLongitude(c.getBlurredLongitude());
        return d;
    }
}
