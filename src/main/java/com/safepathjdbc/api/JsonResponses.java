package com.safepathjdbc.api;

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
import java.util.UUID;

/**
 * Shared JSON response helpers. Client messages stay generic; details go to logs.
 */
public final class JsonResponses {

    private static final Logger log = LoggerFactory.getLogger(JsonResponses.class);

    public static final Gson GSON = new GsonBuilder()
        .registerTypeAdapter(LocalDateTime.class, (JsonSerializer<LocalDateTime>) (src, typeOfSrc, context) ->
            context.serialize(src.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)))
        .create();

    private JsonResponses() {}

    public static void writeJson(HttpServletResponse resp, int status, Object body) throws IOException {
        resp.setStatus(status);
        resp.setContentType("application/json;charset=UTF-8");
        resp.getWriter().write(GSON.toJson(body));
    }

    public static void writeError(HttpServletResponse resp, int status, String clientMessage) throws IOException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", clientMessage);
        writeJson(resp, status, body);
    }

    public static void writeServerError(HttpServletResponse resp, String clientMessage, Throwable t) throws IOException {
        String correlationId = UUID.randomUUID().toString().substring(0, 8);
        log.error("Request failed correlationId={}: {}", correlationId, t.getMessage(), t);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", clientMessage);
        body.put("correlationId", correlationId);
        writeJson(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, body);
    }
}
