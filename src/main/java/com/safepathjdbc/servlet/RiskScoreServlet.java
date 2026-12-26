package com.safepathjdbc.servlet;

import com.safepathjdbc.config.AppContext;
import com.safepathjdbc.dto.TaskStatusResponse;
import com.safepathjdbc.service.RiskScoreUpdateServiceJdbc;
import com.safepathjdbc.web.AdminAuth;
import com.safepathjdbc.web.JsonResponses;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

/**
 * Admin risk-score job API (shared service instance via AppContext).
 *
 *  POST /api/admin/risk-score/update
 *  POST /api/admin/risk-score/update/force
 *  GET  /api/admin/risk-score/status/{id}
 *  GET  /api/admin/risk-score/status/latest
 */
@WebServlet(urlPatterns = "/api/admin/risk-score/*")
public class RiskScoreServlet extends HttpServlet {

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        if (!AdminAuth.requireAdmin(req, resp)) {
            return;
        }

        String path = req.getPathInfo();
        try {
            RiskScoreUpdateServiceJdbc service = AppContext.from(getServletContext()).riskScoreUpdateService();
            if (path != null && path.startsWith("/update")) {
                boolean force = path.endsWith("/force");
                String taskId = force ? service.triggerUpdateForce() : service.triggerUpdate();
                if (taskId == null) {
                    JsonResponses.writeError(resp, HttpServletResponse.SC_CONFLICT, "Task already running");
                    return;
                }
                TaskStatusResponse status = service.getTaskStatus(taskId);
                JsonResponses.writeJson(resp, HttpServletResponse.SC_OK, status);
            } else {
                JsonResponses.writeNotFound(resp, "Unknown action");
            }
        } catch (Exception e) {
            JsonResponses.writeServerError(resp, "Failed to trigger risk score update", e);
        }
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        if (!AdminAuth.requireAdmin(req, resp)) {
            return;
        }

        String path = req.getPathInfo();
        try {
            RiskScoreUpdateServiceJdbc service = AppContext.from(getServletContext()).riskScoreUpdateService();
            if (path != null && path.startsWith("/status/latest")) {
                TaskStatusResponse status = service.getLatestTaskStatus();
                if (status == null) {
                    JsonResponses.writeNotFound(resp, "No task found");
                } else {
                    JsonResponses.writeJson(resp, HttpServletResponse.SC_OK, status);
                }
            } else if (path != null && path.startsWith("/status/")) {
                String taskId = path.substring("/status/".length());
                TaskStatusResponse status = service.getTaskStatus(taskId);
                if (status == null) {
                    JsonResponses.writeNotFound(resp, "Task not found");
                } else {
                    JsonResponses.writeJson(resp, HttpServletResponse.SC_OK, status);
                }
            } else {
                JsonResponses.writeNotFound(resp, "Unknown action");
            }
        } catch (Exception e) {
            JsonResponses.writeServerError(resp, "Failed to load task status", e);
        }
    }
}
