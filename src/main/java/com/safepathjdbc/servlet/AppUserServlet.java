package com.safepathjdbc.servlet;

import com.safepathjdbc.dao.AppUserDao;
import com.safepathjdbc.model.AppUser;
import com.safepathjdbc.util.InputValidator;
import com.safepathjdbc.util.PasswordHasher;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

@WebServlet(urlPatterns = "/users")
public class AppUserServlet extends HttpServlet {
    private static final Logger LOG = Logger.getLogger(AppUserServlet.class.getName());
    private final AppUserDao dao = new AppUserDao();

    @Override
    public void init() throws ServletException {
        super.init();
        try {
            com.safepathjdbc.util.DatabaseInitializer.initializeIfNeeded();
        } catch (Exception e) {
            LOG.log(Level.WARNING, "Database initialization warning", e);
        }
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        try {
            com.safepathjdbc.util.DatabaseInitializer.initializeIfNeeded();

            String idParam = req.getParameter("id");
            String searchEmail = req.getParameter("searchEmail");

            if (idParam != null && !idParam.isEmpty()) {
                Long id = Long.valueOf(idParam);
                AppUser u = dao.findById(id);
                req.setAttribute("users", u == null ? java.util.List.of() : java.util.List.of(u));
                if (u == null) {
                    resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                }
            } else if (searchEmail != null && !searchEmail.trim().isEmpty()) {
                String trimmedEmail = InputValidator.requireBounded(searchEmail, "searchEmail", 255);
                List<AppUser> users = dao.searchByEmail(trimmedEmail);
                req.setAttribute("users", users);
                req.setAttribute("searchEmail", trimmedEmail);
            } else {
                List<AppUser> users = dao.findAll();
                req.setAttribute("users", users);
            }
            req.getRequestDispatcher("/WEB-INF/jsp/users.jsp").forward(req, resp);
        } catch (IllegalArgumentException e) {
            resp.sendError(HttpServletResponse.SC_BAD_REQUEST, "Invalid user query");
        } catch (SQLException e) {
            LOG.log(Level.SEVERE, "Unable to load users", e);
            throw new ServletException("Unable to load users");
        } catch (Exception e) {
            LOG.log(Level.SEVERE, "Unable to load users", e);
            throw new ServletException("Unable to load users");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String action = req.getParameter("action");
        try {
            if ("create".equals(action)) {
                AppUser u = new AppUser();
                u.setEmail(requireEmail(req.getParameter("email")));
                u.setPasswordHash(PasswordHasher.hash(req.getParameter("password")));
                dao.create(u);
            } else if ("update".equals(action)) {
                Long id = Long.valueOf(req.getParameter("id"));
                AppUser u = dao.findById(id);
                if (u == null) {
                    resp.sendError(HttpServletResponse.SC_NOT_FOUND, "User not found");
                    return;
                }
                u.setEmail(requireEmail(req.getParameter("email")));
                String password = req.getParameter("password");
                if (password != null && !password.isEmpty()) {
                    u.setPasswordHash(PasswordHasher.hash(password));
                }
                dao.update(u);
            } else if ("delete".equals(action)) {
                Long id = Long.valueOf(req.getParameter("id"));
                dao.delete(id);
            }
            resp.sendRedirect(req.getContextPath() + "/users");
        } catch (IllegalArgumentException e) {
            resp.sendError(HttpServletResponse.SC_BAD_REQUEST, "Invalid user data");
        } catch (SQLException e) {
            LOG.log(Level.SEVERE, "Unable to update users", e);
            throw new ServletException("Unable to update users");
        }
    }

    private static String requireEmail(String email) {
        String value = InputValidator.requireBounded(email, "email", 255);
        if (!value.contains("@") || value.length() < 5) {
            throw new IllegalArgumentException("email is invalid");
        }
        return value;
    }
}
