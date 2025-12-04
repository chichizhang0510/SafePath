package com.safepathjdbc.servlet;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.safepathjdbc.dao.UserAlertDao;
import com.safepathjdbc.dto.CreateUserAlertRequest;
import com.safepathjdbc.dto.UserAlertDto;
import com.safepathjdbc.model.UserAlert;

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
 * JDBC implementation of /api/user-alerts REST endpoints.
 *
 *  POST /api/user-alerts              -> create alert
 *  GET  /api/user-alerts/user/{id}    -> list alerts by user id
 */
@WebServlet(urlPatterns = "/api/user-alerts/*")
public class ApiUserAlertServlet extends HttpServlet {

    private final UserAlertDao dao = new UserAlertDao();
    private final Gson gson = new GsonBuilder().create();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json;charset=UTF-8");

        try (BufferedReader reader = new BufferedReader(
            new InputStreamReader(req.getInputStream(), StandardCharsets.UTF_8))) {

            CreateUserAlertRequest body = gson.fromJson(reader, CreateUserAlertRequest.class);
            if (body == null || body.getUserId() == null) {
                resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                resp.getWriter().write("{\"error\":\"userId is required\"}");
                return;
            }

            UserAlert a = new UserAlert();
            a.setUserId(body.getUserId());
            a.setRadiusM(body.getRadiusM());
            a.setCenterLat(body.getCenterLat());
            a.setCenterLon(body.getCenterLon());
            a.setCrimeTypeFilter(body.getCrimeTypeFilter());
            a.setActiveFlag(body.getActiveFlag());

            UserAlert saved = dao.create(a);
            UserAlertDto dto = toDto(saved);

            resp.setStatus(HttpServletResponse.SC_CREATED);
            resp.setHeader("Location", "/api/user-alerts/" + saved.getAlertId());
            resp.getWriter().write(gson.toJson(dto));
        } catch (SQLException e) {
            e.printStackTrace();
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write("{\"error\":\"Database error: " + e.getMessage() + "\"}");
        }
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json;charset=UTF-8");
        String path = req.getPathInfo(); // e.g. "/user/{id}"

        if (path == null || !path.startsWith("/user/")) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            resp.getWriter().write("{\"error\":\"Expected /user/{userId}\"}");
            return;
        }

        String idStr = path.substring("/user/".length());
        try {
            int userId = Integer.parseInt(idStr);
            List<UserAlert> list = dao.findByUserId(userId);
            List<UserAlertDto> dtoList = new ArrayList<>();
            for (UserAlert a : list) {
                dtoList.add(toDto(a));
            }
            resp.getWriter().write(gson.toJson(dtoList));
        } catch (NumberFormatException e) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            resp.getWriter().write("{\"error\":\"Invalid user id\"}");
        } catch (SQLException e) {
            e.printStackTrace();
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write("{\"error\":\"Database error: " + e.getMessage() + "\"}");
        }
    }

    private UserAlertDto toDto(UserAlert a) {
        if (a == null) return null;
        UserAlertDto d = new UserAlertDto();
        d.setAlertId(a.getAlertId());
        d.setUserId(a.getUserId());
        d.setRadiusM(a.getRadiusM());
        d.setCenterLat(a.getCenterLat());
        d.setCenterLon(a.getCenterLon());
        d.setCrimeTypeFilter(a.getCrimeTypeFilter());
        d.setActiveFlag(a.getActiveFlag());
        d.setCreatedAt(a.getCreatedAt());
        d.setUpdatedAt(a.getUpdatedAt());
        return d;
    }
}


