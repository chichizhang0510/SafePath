package com.safepathjdbc.util;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonSerializer;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * Shared Gson instance that serializes LocalDateTime as ISO-8601 strings.
 */
public final class JsonSupport {
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private static final Gson GSON = new GsonBuilder()
        .registerTypeAdapter(LocalDateTime.class, (JsonSerializer<LocalDateTime>) (src, type, ctx) ->
            src == null ? null : new JsonPrimitive(src.format(FORMAT)))
        .registerTypeAdapter(LocalDateTime.class, (JsonDeserializer<LocalDateTime>) (json, type, ctx) -> {
            if (json == null || json.isJsonNull()) {
                return null;
            }
            String raw = json.getAsString();
            if (raw == null || raw.isBlank()) {
                return null;
            }
            try {
                return LocalDateTime.parse(raw, FORMAT);
            } catch (DateTimeParseException e) {
                return LocalDateTime.parse(raw);
            }
        })
        .create();

    private JsonSupport() {}

    public static Gson gson() {
        return GSON;
    }
}
