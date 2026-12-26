package com.safepathjdbc.servlet;

import com.safepathjdbc.dao.AppUserDao;
import com.safepathjdbc.dto.AppUserDto;
import com.safepathjdbc.dto.CreateUserRequest;
import com.safepathjdbc.model.AppUser;
import com.safepathjdbc.util.ApiErrors;
import com.safepathjdbc.util.InputValidator;
import com.safepathjdbc.util.JsonSupport;
import com.safepathjdbc.util.PasswordHasher;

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

@WebServlet(urlPatterns = "/api/users/*")
public class ApiUserServlet extends HttpServlet {

    private final AppUserDao dao = new AppUserDao();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json;charset=UTF-8");

        try (BufferedReader reader = new BufferedReader(
            new InputStreamReader(req.getInputStream(), StandardCharsets.UTF_8))) {

            CreateUserRequest body;
            try {
                body = JsonSupport.gson().fromJson(reader, CreateUserRequest.class);
            } catch (Exception e) {
                ApiErrors.badRequest(resp, "Invalid JSON body");
                return;
            }
            if (body == null || body.getEmail() == null || body.getEmail().isBlank()) {
                ApiErrors.badRequest(resp, "email is required");
                return;
            }
            String email = InputValidator.requireBounded(body.getEmail(), "email", 255);
            if (!email.contains("@") || email.length() < 5) {
                ApiErrors.badRequest(resp, "email is invalid");
                return;
            }
            if (body.getPassword() == null || body.getPassword().isBlank()) {
                ApiErrors.badRequest(resp, "password is required");
                return;
            }

            AppUser u = new AppUser();
            u.setEmail(email);
            u.setPasswordHash(PasswordHasher.hash(body.getPassword()));

            AppUser saved = dao.create(u);
            resp.setStatus(HttpServletResponse.SC_CREATED);
            resp.setHeader("Location", "/api/users/" + saved.getUserId());
            resp.getWriter().write(JsonSupport.gson().toJson(toDto(saved)));
        } catch (IllegalArgumentException e) {
            ApiErrors.badRequest(resp, e.getMessage());
        } catch (SQLException e) {
            ApiErrors.serverError(resp, "Unable to create user", e);
        }
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json;charset=UTF-8");
        String path = req.getPathInfo();

        if (path == null || path.length() <= 1) {
            ApiErrors.badRequest(resp, "User id is required");
            return;
        }

        try {
            Long id = Long.parseLong(path.substring(1));
            AppUser u = dao.findById(id);
            if (u == null) {
                ApiErrors.write(resp, HttpServletResponse.SC_NOT_FOUND, "User not found");
                return;
            }
            resp.getWriter().write(JsonSupport.gson().toJson(toDto(u)));
        } catch (NumberFormatException e) {
            ApiErrors.badRequest(resp, "Invalid user id");
        } catch (SQLException e) {
            ApiErrors.serverError(resp, "Unable to load user", e);
        }
    }

    private AppUserDto toDto(AppUser u) {
        if (u == null) return null;
        AppUserDto d = new AppUserDto();
        d.setUserId(u.getUserId());
        d.setEmail(u.getEmail());
        d.setCreatedAt(u.getCreatedAt());
        return d;
    }
}
