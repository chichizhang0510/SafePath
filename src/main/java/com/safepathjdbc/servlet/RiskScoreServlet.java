package com.safepathjdbc.servlet;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSerializer;
import com.safepathjdbc.dto.TaskStatusResponse;
import com.safepathjdbc.service.RiskScoreUpdateServiceJdbc;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * JDBC version of risk score admin API.
 *
 *  POST /api/admin/risk-score/update        -> trigger update (if no running task)
 *  POST /api/admin/risk-score/update/force  -> force trigger new task
 *  GET  /api/admin/risk-score/status/{id}   -> get status by task id
 *  GET  /api/admin/risk-score/status/latest -> get latest task status
 */
@WebServlet(urlPatterns = "/api/admin/risk-score/*")
public class RiskScoreServlet extends HttpServlet {

    private final RiskScoreUpdateServiceJdbc service = new RiskScoreUpdateServiceJdbc();
    private final Gson gson = new GsonBuilder()
        .registerTypeAdapter(LocalDateTime.class, (JsonSerializer<LocalDateTime>) (src, typeOfSrc, context) -> 
            context.serialize(src.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)))
        .create();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json;charset=UTF-8");
        String path = req.getPathInfo(); // e.g. "/update" or "/update/force"

        try {
            if (path != null && path.startsWith("/update")) {
                boolean force = path.endsWith("/force");
                String taskId = force ? service.triggerUpdateForce() : service.triggerUpdate();
                if (taskId == null) {
                    resp.setStatus(HttpServletResponse.SC_CONFLICT);
                    resp.getWriter().write("{\"error\":\"Task already running\"}");
                    return;
                }
                TaskStatusResponse status = service.getTaskStatus(taskId);
                resp.getWriter().write(gson.toJson(status));
            } else {
                resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                resp.getWriter().write("{\"error\":\"Unknown action\"}");
            }
        } catch (Exception e) {
            e.printStackTrace();
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write("{\"error\":\"Server error: " + e.getMessage() + "\"}");
        }
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json;charset=UTF-8");
        String path = req.getPathInfo(); // e.g. "/status/{id}" or "/status/latest"

        try {
            if (path != null && path.startsWith("/status/latest")) {
                TaskStatusResponse status = service.getLatestTaskStatus();
                if (status == null) {
                    resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                    resp.getWriter().write("{\"error\":\"No task found\"}");
                } else {
                    resp.getWriter().write(gson.toJson(status));
                }
            } else if (path != null && path.startsWith("/status/")) {
                String taskId = path.substring("/status/".length());
                TaskStatusResponse status = service.getTaskStatus(taskId);
                if (status == null) {
                    resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                    resp.getWriter().write("{\"error\":\"Task not found\"}");
                } else {
                    resp.getWriter().write(gson.toJson(status));
                }
            } else {
                resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                resp.getWriter().write("{\"error\":\"Unknown action\"}");
            }
        } catch (Exception e) {
            e.printStackTrace();
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write("{\"error\":\"Server error: " + e.getMessage() + "\"}");
        }
    }
}


