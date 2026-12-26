package com.safepathjdbc.servlet;

import com.safepathjdbc.dao.UserAlertDao;
import com.safepathjdbc.dto.CreateUserAlertRequest;
import com.safepathjdbc.dto.UserAlertDto;
import com.safepathjdbc.model.UserAlert;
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

@WebServlet(urlPatterns = "/api/user-alerts/*")
public class ApiUserAlertServlet extends HttpServlet {

    private final UserAlertDao dao = new UserAlertDao();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json;charset=UTF-8");

        try (BufferedReader reader = new BufferedReader(
            new InputStreamReader(req.getInputStream(), StandardCharsets.UTF_8))) {

            CreateUserAlertRequest body;
            try {
                body = JsonSupport.gson().fromJson(reader, CreateUserAlertRequest.class);
            } catch (Exception e) {
                ApiErrors.badRequest(resp, "Invalid JSON body");
                return;
            }
            if (body == null || body.getUserId() == null) {
                ApiErrors.badRequest(resp, "userId is required");
                return;
            }
            if (body.getCenterLat() != null && !InputValidator.isValidLatitude(body.getCenterLat())) {
                ApiErrors.badRequest(resp, "centerLat is out of range");
                return;
            }
            if (body.getCenterLon() != null && !InputValidator.isValidLongitude(body.getCenterLon())) {
                ApiErrors.badRequest(resp, "centerLon is out of range");
                return;
            }
            if (body.getRadiusM() != null && (body.getRadiusM() <= 0 || body.getRadiusM() > InputValidator.MAX_RADIUS_M)) {
                ApiErrors.badRequest(resp, "radiusM is out of range");
                return;
            }

            UserAlert a = new UserAlert();
            a.setUserId(body.getUserId());
            a.setRadiusM(body.getRadiusM());
            a.setCenterLat(body.getCenterLat());
            a.setCenterLon(body.getCenterLon());
            a.setCrimeTypeFilter(InputValidator.optionalBounded(body.getCrimeTypeFilter(), 100));
            a.setActiveFlag(body.getActiveFlag());

            UserAlert saved = dao.create(a);
            resp.setStatus(HttpServletResponse.SC_CREATED);
            resp.setHeader("Location", "/api/user-alerts/" + saved.getAlertId());
            resp.getWriter().write(JsonSupport.gson().toJson(toDto(saved)));
        } catch (IllegalArgumentException e) {
            ApiErrors.badRequest(resp, e.getMessage());
        } catch (SQLException e) {
            ApiErrors.serverError(resp, "Unable to create alert", e);
        }
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json;charset=UTF-8");
        String path = req.getPathInfo();

        if (path == null || !path.startsWith("/user/")) {
            ApiErrors.badRequest(resp, "Expected /user/{userId}");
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
            resp.getWriter().write(JsonSupport.gson().toJson(dtoList));
        } catch (NumberFormatException e) {
            ApiErrors.badRequest(resp, "Invalid user id");
        } catch (SQLException e) {
            ApiErrors.serverError(resp, "Unable to load alerts", e);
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
