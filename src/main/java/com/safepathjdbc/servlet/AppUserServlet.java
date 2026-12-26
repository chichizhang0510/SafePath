package com.safepathjdbc.servlet;

import com.safepathjdbc.dao.AppUserDao;
import com.safepathjdbc.model.AppUser;
import com.safepathjdbc.service.UserService;
import com.safepathjdbc.util.DatabaseInitializer;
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

    private final AppUserDao dao = new AppUserDao();
    private final UserService userService = new UserService(dao);

    @Override
    public void init() throws ServletException {
        super.init();
        try {
            DatabaseInitializer.initializeIfNeeded();
        } catch (Exception e) {
            log.warn("Database initialization deferred: {}", e.getMessage());
        }
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        try {
            DatabaseInitializer.initializeIfNeeded();
            String idParam = req.getParameter("id");
            String searchEmail = req.getParameter("searchEmail");

            if (idParam != null && !idParam.isEmpty()) {
                Long id = Long.valueOf(idParam);
                AppUser u = dao.findById(id);
                req.setAttribute("users", u == null ? List.of() : List.of(u));
                if (u == null) {
                    resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                }
            } else if (searchEmail != null && !searchEmail.trim().isEmpty()) {
                String trimmedEmail = searchEmail.trim();
                List<AppUser> users = dao.searchByEmail(trimmedEmail);
                req.setAttribute("users", users);
                req.setAttribute("searchEmail", trimmedEmail);
            } else {
                req.setAttribute("users", dao.findAll());
            }
            req.getRequestDispatcher("/WEB-INF/jsp/users.jsp").forward(req, resp);
        } catch (SQLException e) {
            throw new ServletException("Database error", e);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String action = req.getParameter("action");
        try {
            if ("create".equals(action)) {
                userService.createFromForm(req.getParameter("email"), req.getParameter("password"));
            } else if ("update".equals(action)) {
                Long id = Long.valueOf(req.getParameter("id"));
                AppUser u = dao.findById(id);
                if (u == null) {
                    throw new ServletException("User not found: " + id);
                }
                userService.updatePasswordIfPresent(u, req.getParameter("email"), req.getParameter("password"));
            } else if ("delete".equals(action)) {
                dao.delete(Long.valueOf(req.getParameter("id")));
            }
            resp.sendRedirect(req.getContextPath() + "/users");
        } catch (IllegalArgumentException e) {
            throw new ServletException(e.getMessage(), e);
        } catch (SQLException e) {
            throw new ServletException("Database error", e);
        }
    }
}
