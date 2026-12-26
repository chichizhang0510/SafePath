package com.safepathjdbc.servlet;

import com.safepathjdbc.dto.TaskStatusResponse;
import com.safepathjdbc.service.RiskScoreUpdateServiceJdbc;
import com.safepathjdbc.util.ApiErrors;
import com.safepathjdbc.util.JsonSupport;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 *  POST /api/admin/risk-score/update
 *  POST /api/admin/risk-score/update/force
 *  GET  /api/admin/risk-score/status/{id}
 *  GET  /api/admin/risk-score/status/latest
 */
@WebServlet(urlPatterns = "/api/admin/risk-score/*")
public class RiskScoreServlet extends HttpServlet {

    private final RiskScoreUpdateServiceJdbc service = RiskScoreUpdateServiceJdbc.getInstance();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json;charset=UTF-8");
        String path = req.getPathInfo();

        try {
            if (path != null && path.startsWith("/update")) {
                String taskId = path.contains("/force") ? service.triggerUpdateForce() : service.triggerUpdate();
                if (taskId == null) {
                    resp.setStatus(HttpServletResponse.SC_CONFLICT);
                    resp.getWriter().write("{\"error\":\"Task already running\"}");
                    return;
                }
                TaskStatusResponse status = service.getTaskStatus(taskId);
                resp.getWriter().write(JsonSupport.gson().toJson(status));
            } else {
                ApiErrors.write(resp, HttpServletResponse.SC_NOT_FOUND, "Unknown action");
            }
        } catch (Exception e) {
            ApiErrors.serverError(resp, "Unable to start risk-score update", e);
        }
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json;charset=UTF-8");
        String path = req.getPathInfo();

        try {
            if (path != null && path.startsWith("/status/latest")) {
                TaskStatusResponse status = service.getLatestTaskStatus();
                if (status == null) {
                    ApiErrors.write(resp, HttpServletResponse.SC_NOT_FOUND, "No task found");
                } else {
                    resp.getWriter().write(JsonSupport.gson().toJson(status));
                }
            } else if (path != null && path.startsWith("/status/")) {
                String taskId = path.substring("/status/".length());
                TaskStatusResponse status = service.getTaskStatus(taskId);
                if (status == null) {
                    ApiErrors.write(resp, HttpServletResponse.SC_NOT_FOUND, "Task not found");
                } else {
                    resp.getWriter().write(JsonSupport.gson().toJson(status));
                }
            } else {
                ApiErrors.write(resp, HttpServletResponse.SC_NOT_FOUND, "Unknown action");
            }
        } catch (Exception e) {
            ApiErrors.serverError(resp, "Unable to read task status", e);
        }
    }
}
