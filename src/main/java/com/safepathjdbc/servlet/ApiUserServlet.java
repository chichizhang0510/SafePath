package com.safepathjdbc.servlet;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.safepathjdbc.dao.AppUserDao;
import com.safepathjdbc.dto.AppUserDto;
import com.safepathjdbc.dto.CreateUserRequest;
import com.safepathjdbc.model.AppUser;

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
 * JDBC implementation of /api/users REST endpoints.
 *
 *  POST /api/users      -> create user
 *  GET  /api/users/{id} -> get user by id
 */
@WebServlet(urlPatterns = "/api/users/*")
public class ApiUserServlet extends HttpServlet {

    private final AppUserDao dao = new AppUserDao();
    private final Gson gson = new GsonBuilder().create();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json;charset=UTF-8");

        try (BufferedReader reader = new BufferedReader(
            new InputStreamReader(req.getInputStream(), StandardCharsets.UTF_8))) {

            CreateUserRequest body = gson.fromJson(reader, CreateUserRequest.class);
            if (body == null || body.getEmail() == null || body.getEmail().isBlank()) {
                resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                resp.getWriter().write("{\"error\":\"email is required\"}");
                return;
            }

            AppUser u = new AppUser();
            u.setEmail(body.getEmail());
            u.setPasswordHash(body.getPassword());

            AppUser saved = dao.create(u);
            AppUserDto dto = toDto(saved);

            resp.setStatus(HttpServletResponse.SC_CREATED);
            resp.setHeader("Location", "/api/users/" + saved.getUserId());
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
        String path = req.getPathInfo(); // "/{id}"

        if (path == null || path.length() <= 1) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            resp.getWriter().write("{\"error\":\"User id is required\"}");
            return;
        }

        try {
            Long id = Long.parseLong(path.substring(1));
            AppUser u = dao.findById(id);
            if (u == null) {
                resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                resp.getWriter().write("{\"error\":\"User not found\"}");
                return;
            }
            resp.getWriter().write(gson.toJson(toDto(u)));
        } catch (NumberFormatException e) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            resp.getWriter().write("{\"error\":\"Invalid user id\"}");
        } catch (SQLException e) {
            e.printStackTrace();
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write("{\"error\":\"Database error: " + e.getMessage() + "\"}");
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


