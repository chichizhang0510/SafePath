package com.safepathjdbc.servlet;

import com.safepathjdbc.dao.CrimeReportDao;
import com.safepathjdbc.dto.CreateCrimeReportRequest;
import com.safepathjdbc.dto.CrimeReportDto;
import com.safepathjdbc.model.CrimeReport;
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
import java.util.ArrayList;
import java.util.List;

@WebServlet(urlPatterns = "/api/crime-reports/*")
public class ApiCrimeReportServlet extends HttpServlet {

    private final CrimeReportDao dao = new CrimeReportDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json;charset=UTF-8");
        String path = req.getPathInfo();

        try {
            if (path == null || "/".equals(path)) {
                List<CrimeReport> list = dao.findRecent(InputValidator.MAX_LIMIT);
                List<CrimeReportDto> dtoList = new ArrayList<>();
                for (CrimeReport c : list) {
                    dtoList.add(toDto(c));
                }
                resp.getWriter().write(JsonSupport.gson().toJson(dtoList));
            } else {
                String id = path.substring(1);
                if (!InputValidator.isSafeIdentifier(id, 50)) {
                    ApiErrors.badRequest(resp, "Invalid report id");
                    return;
                }
                CrimeReport c = dao.findById(id);
                if (c == null) {
                    ApiErrors.write(resp, HttpServletResponse.SC_NOT_FOUND, "Crime report not found");
                    return;
                }
                resp.getWriter().write(JsonSupport.gson().toJson(toDto(c)));
            }
        } catch (SQLException e) {
            ApiErrors.serverError(resp, "Unable to load crime reports", e);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json;charset=UTF-8");

        try (BufferedReader reader = new BufferedReader(
            new InputStreamReader(req.getInputStream(), StandardCharsets.UTF_8))) {

            CreateCrimeReportRequest body;
            try {
                body = JsonSupport.gson().fromJson(reader, CreateCrimeReportRequest.class);
            } catch (Exception e) {
                ApiErrors.badRequest(resp, "Invalid JSON body");
                return;
            }
            if (body == null || body.getReportNumber() == null || body.getReportNumber().isBlank()) {
                ApiErrors.badRequest(resp, "reportNumber is required");
                return;
            }
            if (body.getBlurredLatitude() != null && !InputValidator.isValidLatitude(body.getBlurredLatitude())) {
                ApiErrors.badRequest(resp, "latitude is out of range");
                return;
            }
            if (body.getBlurredLongitude() != null && !InputValidator.isValidLongitude(body.getBlurredLongitude())) {
                ApiErrors.badRequest(resp, "longitude is out of range");
                return;
            }

            CrimeReport c = new CrimeReport();
            c.setReportNumber(InputValidator.requireBounded(body.getReportNumber(), "reportNumber", 50));
            c.setReportDatetime(body.getReportDatetime());
            c.setPrecinct(InputValidator.optionalBounded(body.getPrecinct(), 100));
            c.setSector(InputValidator.optionalBounded(body.getSector(), 10));
            c.setBeat(InputValidator.optionalBounded(body.getBeat(), 10));
            c.setMcppNeighborhood(InputValidator.optionalBounded(body.getMcppNeighborhood(), 100));
            c.setBlurredAddress(InputValidator.optionalBounded(body.getBlurredAddress(), 255));
            c.setBlurredLatitude(body.getBlurredLatitude());
            c.setBlurredLongitude(body.getBlurredLongitude());

            CrimeReport saved = dao.create(c);
            resp.setStatus(HttpServletResponse.SC_CREATED);
            resp.setHeader("Location", "/api/crime-reports/" + saved.getReportNumber());
            resp.getWriter().write(JsonSupport.gson().toJson(toDto(saved)));
        } catch (IllegalArgumentException e) {
            ApiErrors.badRequest(resp, e.getMessage());
        } catch (SQLException e) {
            ApiErrors.serverError(resp, "Unable to create crime report", e);
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json;charset=UTF-8");
        String path = req.getPathInfo();

        if (path == null || path.length() <= 1) {
            ApiErrors.badRequest(resp, "Report id is required");
            return;
        }

        String id = path.substring(1);
        try {
            boolean deleted = dao.delete(id);
            if (!deleted) {
                ApiErrors.write(resp, HttpServletResponse.SC_NOT_FOUND, "Crime report not found");
            } else {
                resp.setStatus(HttpServletResponse.SC_NO_CONTENT);
            }
        } catch (SQLException e) {
            ApiErrors.serverError(resp, "Unable to delete crime report", e);
        }
    }

    private CrimeReportDto toDto(CrimeReport c) {
        if (c == null) return null;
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
