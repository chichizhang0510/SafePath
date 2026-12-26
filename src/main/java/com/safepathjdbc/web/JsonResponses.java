package com.safepathjdbc.web;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSerializer;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Consistent JSON responses that never leak SQL / internal exception details to clients.
 */
public final class JsonResponses {

    private static final Logger log = LoggerFactory.getLogger(JsonResponses.class);
    private static final DateTimeFormatter ISO = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    public static final Gson GSON = new GsonBuilder()
        .registerTypeAdapter(LocalDateTime.class,
            (JsonSerializer<LocalDateTime>) (src, typeOfSrc, context) ->
                src == null ? null : context.serialize(src.format(ISO)))
        .create();

    private JsonResponses() {}

    public static void writeJson(HttpServletResponse resp, int status, Object body) throws IOException {
        resp.setStatus(status);
        resp.setContentType("application/json;charset=UTF-8");
        resp.getWriter().write(GSON.toJson(body));
    }

    public static void writeError(HttpServletResponse resp, int status, String clientMessage) throws IOException {
        Map<String, String> body = new LinkedHashMap<>();
        body.put("error", clientMessage);
        writeJson(resp, status, body);
    }

    public static void writeServerError(HttpServletResponse resp, String clientMessage, Exception e) throws IOException {
        log.error(clientMessage, e);
        writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, clientMessage);
    }

    public static void writeBadRequest(HttpServletResponse resp, String message) throws IOException {
        writeError(resp, HttpServletResponse.SC_BAD_REQUEST, message);
    }

    public static void writeUnauthorized(HttpServletResponse resp) throws IOException {
        writeError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Unauthorized");
    }

    public static void writeNotFound(HttpServletResponse resp, String message) throws IOException {
        writeError(resp, HttpServletResponse.SC_NOT_FOUND, message);
    }
}
