package com.safepathjdbc.servlet;

import com.safepathjdbc.config.AppContext;
import com.safepathjdbc.dao.AppUserDao;
import com.safepathjdbc.model.AppUser;
import com.safepathjdbc.security.PasswordHasher;
import com.safepathjdbc.web.AdminAuth;
import com.safepathjdbc.web.InputValidators;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;

@WebServlet(urlPatterns = "/users")
public class AppUserServlet extends HttpServlet {

    private static final Logger log = LoggerFactory.getLogger(AppUserServlet.class);

    private AppUserDao dao() {
        return AppContext.from(getServletContext()).appUserDao();
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        try {
            String idParam = req.getParameter("id");
            String searchEmail = req.getParameter("searchEmail");

            if (idParam != null && !idParam.isEmpty()) {
                Long id = Long.valueOf(idParam);
                AppUser u = dao().findById(id);
                req.setAttribute("users", u == null ? List.of() : List.of(u));
                if (u == null) {
                    resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                }
            } else if (searchEmail != null && !searchEmail.trim().isEmpty()) {
                String trimmedEmail = searchEmail.trim();
                List<AppUser> users = dao().searchByEmail(trimmedEmail);
                req.setAttribute("users", users);
                req.setAttribute("searchEmail", trimmedEmail);
            } else {
                req.setAttribute("users", dao().findAll());
            }
            req.getRequestDispatcher("/WEB-INF/jsp/users.jsp").forward(req, resp);
        } catch (SQLException e) {
            throw new ServletException("Database error", e);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        if (!AdminAuth.requireAdmin(req, resp)) {
            return;
        }

        String action = req.getParameter("action");
        try {
            if ("create".equals(action)) {
                String email = req.getParameter("email");
                String password = req.getParameter("password");
                if (!InputValidators.isValidEmail(email)) {
                    throw new ServletException("Valid email is required");
                }
                if (password == null || password.length() < 8) {
                    throw new ServletException("Password must be at least 8 characters");
                }
                AppUser u = new AppUser();
                u.setEmail(email.trim().toLowerCase());
                u.setPasswordHash(PasswordHasher.hash(password));
                dao().create(u);
            } else if ("update".equals(action)) {
                Long id = Long.valueOf(req.getParameter("id"));
                AppUser u = dao().findById(id);
                if (u == null) throw new ServletException("User not found: " + id);
                String email = req.getParameter("email");
                if (!InputValidators.isValidEmail(email)) {
                    throw new ServletException("Valid email is required");
                }
                u.setEmail(email.trim().toLowerCase());
                String password = req.getParameter("password");
                if (password != null && !password.isEmpty()) {
                    if (password.length() < 8) {
                        throw new ServletException("Password must be at least 8 characters");
                    }
                    u.setPasswordHash(PasswordHasher.hash(password));
                }
                dao().update(u);
            } else if ("delete".equals(action)) {
                Long id = Long.valueOf(req.getParameter("id"));
                dao().delete(id);
            }
            resp.sendRedirect(req.getContextPath() + "/users");
        } catch (SQLException e) {
            log.error("User mutation failed", e);
            throw new ServletException("Database error", e);
        }
    }
}
