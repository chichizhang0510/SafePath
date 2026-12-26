package com.safepathjdbc.servlet;

import com.safepathjdbc.config.AppContext;
import com.safepathjdbc.dto.AppUserDto;
import com.safepathjdbc.dto.CreateUserRequest;
import com.safepathjdbc.service.UserService;
import com.safepathjdbc.web.AdminAuth;
import com.safepathjdbc.web.JsonResponses;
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

/**
 * REST user API:
 *  POST /api/users      → create user (password hashed with BCrypt)
 *  GET  /api/users/{id} → get user by id (never returns password hash)
 */
@WebServlet(urlPatterns = "/api/users/*")
public class ApiUserServlet extends HttpServlet {

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        if (!AdminAuth.requireAdmin(req, resp)) {
            return;
        }

        try (BufferedReader reader = new BufferedReader(
            new InputStreamReader(req.getInputStream(), StandardCharsets.UTF_8))) {

            CreateUserRequest body = JsonResponses.GSON.fromJson(reader, CreateUserRequest.class);
            if (body == null) {
                JsonResponses.writeBadRequest(resp, "Request body required");
                return;
            }

            UserService users = AppContext.from(getServletContext()).userService();
            AppUserDto dto = users.create(body.getEmail(), body.getPassword());
            resp.setHeader("Location", "/api/users/" + dto.getUserId());
            JsonResponses.writeJson(resp, HttpServletResponse.SC_CREATED, dto);
        } catch (IllegalArgumentException e) {
            JsonResponses.writeBadRequest(resp, e.getMessage());
        } catch (SQLException e) {
            JsonResponses.writeServerError(resp, "Failed to create user", e);
        }
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String path = req.getPathInfo();
        if (path == null || path.length() <= 1) {
            JsonResponses.writeBadRequest(resp, "User id is required");
            return;
        }

        try {
            long id = Long.parseLong(path.substring(1));
            UserService users = AppContext.from(getServletContext()).userService();
            AppUserDto dto = users.getById(id);
            if (dto == null) {
                JsonResponses.writeNotFound(resp, "User not found");
                return;
            }
            JsonResponses.writeJson(resp, HttpServletResponse.SC_OK, dto);
        } catch (NumberFormatException e) {
            JsonResponses.writeBadRequest(resp, "Invalid user id");
        } catch (SQLException e) {
            JsonResponses.writeServerError(resp, "Failed to load user", e);
        }
    }
}
