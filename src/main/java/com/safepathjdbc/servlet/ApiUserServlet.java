package com.safepathjdbc.servlet;

import com.safepathjdbc.api.JsonResponses;
import com.safepathjdbc.dto.AppUserDto;
import com.safepathjdbc.dto.CreateUserRequest;
import com.safepathjdbc.service.UserService;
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
 * REST endpoints for users. Passwords are hashed before persistence.
 *
 * POST /api/users
 * GET  /api/users/{id}
 */
@WebServlet(urlPatterns = "/api/users/*")
public class ApiUserServlet extends HttpServlet {

    private final UserService userService = new UserService();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        try (BufferedReader reader = new BufferedReader(
            new InputStreamReader(req.getInputStream(), StandardCharsets.UTF_8))) {

            CreateUserRequest body = JsonResponses.GSON.fromJson(reader, CreateUserRequest.class);
            AppUserDto dto = userService.create(body);
            resp.setHeader("Location", "/api/users/" + dto.getUserId());
            JsonResponses.writeJson(resp, HttpServletResponse.SC_CREATED, dto);
        } catch (IllegalArgumentException e) {
            JsonResponses.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } catch (SQLException e) {
            JsonResponses.writeServerError(resp, "Database error", e);
        }
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String path = req.getPathInfo();
        if (path == null || path.length() <= 1) {
            JsonResponses.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "User id is required");
            return;
        }

        try {
            long id = Long.parseLong(path.substring(1));
            AppUserDto dto = userService.getById(id);
            if (dto == null) {
                JsonResponses.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "User not found");
                return;
            }
            JsonResponses.writeJson(resp, HttpServletResponse.SC_OK, dto);
        } catch (NumberFormatException e) {
            JsonResponses.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid user id");
        } catch (SQLException e) {
            JsonResponses.writeServerError(resp, "Database error", e);
        }
    }
}
