package com.safepathjdbc.servlet;

import com.safepathjdbc.api.JsonResponses;
import com.safepathjdbc.dto.TaskStatusResponse;
import com.safepathjdbc.service.RiskScoreUpdateServiceJdbc;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

/**
 * Admin risk-score job API (protected by AdminApiKeyFilter).
 *
 * POST /api/admin/risk-score/update
 * POST /api/admin/risk-score/update/force
 * GET  /api/admin/risk-score/status/{id}
 * GET  /api/admin/risk-score/status/latest
 */
@WebServlet(urlPatterns = "/api/admin/risk-score/*")
public class RiskScoreServlet extends HttpServlet {

    private RiskScoreUpdateServiceJdbc service() {
        Object attr = getServletContext().getAttribute(RiskScoreUpdateServiceJdbc.class.getName());
        if (attr instanceof RiskScoreUpdateServiceJdbc existing) {
            return existing;
        }
        synchronized (getServletContext()) {
            attr = getServletContext().getAttribute(RiskScoreUpdateServiceJdbc.class.getName());
            if (attr instanceof RiskScoreUpdateServiceJdbc existing) {
                return existing;
            }
            RiskScoreUpdateServiceJdbc created = new RiskScoreUpdateServiceJdbc();
            getServletContext().setAttribute(RiskScoreUpdateServiceJdbc.class.getName(), created);
            return created;
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String path = req.getPathInfo();
        try {
            if (path != null && path.startsWith("/update")) {
                String taskId = service().triggerUpdate();
                if (taskId == null) {
                    JsonResponses.writeError(resp, HttpServletResponse.SC_CONFLICT, "Task already running");
                    return;
                }
                TaskStatusResponse status = service().getTaskStatus(taskId);
                JsonResponses.writeJson(resp, HttpServletResponse.SC_OK, status);
            } else {
                JsonResponses.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Unknown action");
            }
        } catch (Exception e) {
            JsonResponses.writeServerError(resp, "Server error", e);
        }
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String path = req.getPathInfo();
        try {
            if (path != null && path.startsWith("/status/latest")) {
                TaskStatusResponse status = service().getLatestTaskStatus();
                if (status == null) {
                    JsonResponses.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "No task found");
                } else {
                    JsonResponses.writeJson(resp, HttpServletResponse.SC_OK, status);
                }
            } else if (path != null && path.startsWith("/status/")) {
                String taskId = path.substring("/status/".length());
                TaskStatusResponse status = service().getTaskStatus(taskId);
                if (status == null) {
                    JsonResponses.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Task not found");
                } else {
                    JsonResponses.writeJson(resp, HttpServletResponse.SC_OK, status);
                }
            } else {
                JsonResponses.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Unknown action");
            }
        } catch (Exception e) {
            JsonResponses.writeServerError(resp, "Server error", e);
        }
    }
}
