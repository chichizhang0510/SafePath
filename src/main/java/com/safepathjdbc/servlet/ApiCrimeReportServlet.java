package com.safepathjdbc.servlet;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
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
 * JDBC implementation of /api/crime-reports REST endpoints.
 *
 *  GET  /api/crime-reports          -> list all
 *  GET  /api/crime-reports/{id}     -> get one
 *  POST /api/crime-reports          -> create
 *  DELETE /api/crime-reports/{id}   -> delete
 */
@WebServlet(urlPatterns = "/api/crime-reports/*")
public class ApiCrimeReportServlet extends HttpServlet {

    private final CrimeReportDao dao = new CrimeReportDao();
    private final Gson gson = new GsonBuilder().create();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json;charset=UTF-8");
        String path = req.getPathInfo(); // null, "/", or "/{id}"

        try {
            if (path == null || "/".equals(path)) {
                // list all
                List<CrimeReport> list = dao.findAll();
                List<CrimeReportDto> dtoList = new ArrayList<>();
                for (CrimeReport c : list) {
                    dtoList.add(toDto(c));
                }
                resp.getWriter().write(gson.toJson(dtoList));
            } else {
                // get by id
                String id = path.substring(1);
                CrimeReport c = dao.findById(id);
                if (c == null) {
                    resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                    resp.getWriter().write("{\"error\":\"Crime report not found\"}");
                    return;
                }
                resp.getWriter().write(gson.toJson(toDto(c)));
            }
        } catch (SQLException e) {
            e.printStackTrace();
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write("{\"error\":\"Database error: " + e.getMessage() + "\"}");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json;charset=UTF-8");

        try (BufferedReader reader = new BufferedReader(
            new InputStreamReader(req.getInputStream(), StandardCharsets.UTF_8))) {

            CreateCrimeReportRequest body = gson.fromJson(reader, CreateCrimeReportRequest.class);
            if (body == null || body.getReportNumber() == null || body.getReportNumber().isBlank()) {
                resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                resp.getWriter().write("{\"error\":\"reportNumber is required\"}");
                return;
            }

            CrimeReport c = new CrimeReport();
            c.setReportNumber(body.getReportNumber());
            c.setReportDatetime(body.getReportDatetime());
            c.setPrecinct(body.getPrecinct());
            c.setSector(body.getSector());
            c.setBeat(body.getBeat());
            c.setMcppNeighborhood(body.getMcppNeighborhood());
            c.setBlurredAddress(body.getBlurredAddress());
            c.setBlurredLatitude(body.getBlurredLatitude());
            c.setBlurredLongitude(body.getBlurredLongitude());

            CrimeReport saved = dao.create(c);
            CrimeReportDto dto = toDto(saved);

            resp.setStatus(HttpServletResponse.SC_CREATED);
            resp.setHeader("Location", "/api/crime-reports/" + saved.getReportNumber());
            resp.getWriter().write(gson.toJson(dto));
        } catch (SQLException e) {
            e.printStackTrace();
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write("{\"error\":\"Database error: " + e.getMessage() + "\"}");
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json;charset=UTF-8");
        String path = req.getPathInfo(); // "/{id}"

        if (path == null || path.length() <= 1) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            resp.getWriter().write("{\"error\":\"Report id is required\"}");
            return;
        }

        String id = path.substring(1);
        try {
            boolean deleted = dao.delete(id);
            if (!deleted) {
                resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                resp.getWriter().write("{\"error\":\"Crime report not found\"}");
            } else {
                resp.setStatus(HttpServletResponse.SC_NO_CONTENT);
            }
        } catch (SQLException e) {
            e.printStackTrace();
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write("{\"error\":\"Database error: " + e.getMessage() + "\"}");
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


