package com.safepathjdbc.servlet;

import com.google.gson.JsonObject;
import com.safepathjdbc.dao.TripSessionDao;
import com.safepathjdbc.model.TripSession;
import com.safepathjdbc.util.ApiErrors;
import com.safepathjdbc.util.InputValidator;
import com.safepathjdbc.util.JsonSupport;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Safe-arrival check-in, shareable trip status, and SOS trigger.
 *
 * POST /api/trips
 * GET  /api/trips/{shareToken}
 * POST /api/trips/{tripId}/check-in
 * POST /api/trips/{tripId}/sos
 * POST /api/trips/{tripId}/heartbeat
 */
@WebServlet(urlPatterns = "/api/trips/*")
public class TripSessionServlet extends HttpServlet {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final TripSessionDao dao = new TripSessionDao();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("application/json;charset=UTF-8");
        String path = req.getPathInfo();
        try {
            if (path == null || "/".equals(path)) {
                createTrip(req, resp);
                return;
            }
            String[] parts = path.substring(1).split("/");
            if (parts.length == 2 && "check-in".equals(parts[1])) {
                checkIn(parts[0], resp);
                return;
            }
            if (parts.length == 2 && "sos".equals(parts[1])) {
                sos(parts[0], req, resp);
                return;
            }
            if (parts.length == 2 && "heartbeat".equals(parts[1])) {
                heartbeat(parts[0], req, resp);
                return;
            }
            ApiErrors.write(resp, HttpServletResponse.SC_NOT_FOUND, "Unknown trip action");
        } catch (IllegalArgumentException e) {
            ApiErrors.badRequest(resp, e.getMessage());
        } catch (Exception e) {
            ApiErrors.serverError(resp, "Unable to update trip", e);
        }
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("application/json;charset=UTF-8");
        String path = req.getPathInfo();
        if (path == null || path.length() <= 1) {
            ApiErrors.badRequest(resp, "Share token is required");
            return;
        }
        String token = path.substring(1);
        if (!InputValidator.isSafeIdentifier(token, 64)) {
            ApiErrors.badRequest(resp, "Invalid share token");
            return;
        }
        try {
            dao.markOverdue();
            TripSession trip = dao.findByShareToken(token);
            if (trip == null) {
                ApiErrors.write(resp, HttpServletResponse.SC_NOT_FOUND, "Trip not found");
                return;
            }
            resp.getWriter().write(JsonSupport.gson().toJson(publicView(trip)));
        } catch (Exception e) {
            ApiErrors.serverError(resp, "Unable to load trip", e);
        }
    }

    private void createTrip(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        JsonObject body = readJson(req);
        double originLat = requiredCoord(body, "originLat", true);
        double originLon = requiredCoord(body, "originLon", false);
        double destLat = requiredCoord(body, "destLat", true);
        double destLon = requiredCoord(body, "destLon", false);
        int minutes = body.has("expectedMinutes") ? body.get("expectedMinutes").getAsInt() : 30;
        if (minutes < 1 || minutes > 24 * 60) {
            throw new IllegalArgumentException("expectedMinutes must be between 1 and 1440");
        }
        String contact = body.has("contactLabel") && !body.get("contactLabel").isJsonNull()
            ? InputValidator.optionalBounded(body.get("contactLabel").getAsString(), 120)
            : null;

        TripSession trip = new TripSession();
        trip.setTripId(UUID.randomUUID().toString());
        trip.setShareToken(newToken());
        trip.setOriginLat(originLat);
        trip.setOriginLon(originLon);
        trip.setDestLat(destLat);
        trip.setDestLon(destLon);
        trip.setLastLat(originLat);
        trip.setLastLon(originLon);
        trip.setContactLabel(contact);
        trip.setExpectedArrivalAt(LocalDateTime.now().plusMinutes(minutes));
        trip.setStatus("ACTIVE");
        dao.create(trip);

        resp.setStatus(HttpServletResponse.SC_CREATED);
        JsonObject out = publicView(trip);
        out.addProperty("tripId", trip.getTripId());
        out.addProperty("sharePath", "/api/trips/" + trip.getShareToken());
        resp.getWriter().write(JsonSupport.gson().toJson(out));
    }

    private void checkIn(String tripId, HttpServletResponse resp) throws Exception {
        requireTripId(tripId);
        TripSession trip = dao.findById(tripId);
        if (trip == null) {
            ApiErrors.write(resp, HttpServletResponse.SC_NOT_FOUND, "Trip not found");
            return;
        }
        dao.updateStatus(tripId, "ARRIVED");
        trip.setStatus("ARRIVED");
        resp.getWriter().write(JsonSupport.gson().toJson(publicView(trip)));
    }

    private void sos(String tripId, HttpServletRequest req, HttpServletResponse resp) throws Exception {
        requireTripId(tripId);
        TripSession trip = dao.findById(tripId);
        if (trip == null) {
            ApiErrors.write(resp, HttpServletResponse.SC_NOT_FOUND, "Trip not found");
            return;
        }
        JsonObject body = readJson(req);
        Double lat = optionalCoord(body, "lat", true);
        Double lon = optionalCoord(body, "lon", false);
        String note = body.has("note") && !body.get("note").isJsonNull()
            ? InputValidator.optionalBounded(body.get("note").getAsString(), 500)
            : null;
        dao.markSos(tripId, lat, lon, note);
        trip = dao.findById(tripId);
        resp.getWriter().write(JsonSupport.gson().toJson(publicView(trip)));
    }

    private void heartbeat(String tripId, HttpServletRequest req, HttpServletResponse resp) throws Exception {
        requireTripId(tripId);
        JsonObject body = readJson(req);
        double lat = requiredCoord(body, "lat", true);
        double lon = requiredCoord(body, "lon", false);
        if (!dao.updateLocation(tripId, lat, lon)) {
            ApiErrors.write(resp, HttpServletResponse.SC_NOT_FOUND, "Active trip not found");
            return;
        }
        dao.markOverdue();
        TripSession trip = dao.findById(tripId);
        resp.getWriter().write(JsonSupport.gson().toJson(publicView(trip)));
    }

    private JsonObject publicView(TripSession trip) {
        JsonObject out = new JsonObject();
        out.addProperty("shareToken", trip.getShareToken());
        out.addProperty("status", trip.getStatus());
        out.addProperty("expectedArrivalAt", trip.getExpectedArrivalAt() == null ? null : trip.getExpectedArrivalAt().toString());
        out.addProperty("contactLabel", trip.getContactLabel());
        out.addProperty("lastLat", trip.getLastLat());
        out.addProperty("lastLon", trip.getLastLon());
        out.addProperty("sosTriggeredAt", trip.getSosTriggeredAt() == null ? null : trip.getSosTriggeredAt().toString());
        return out;
    }

    private JsonObject readJson(HttpServletRequest req) throws IOException {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = req.getReader()) {
            char[] buf = new char[2048];
            int n;
            while ((n = reader.read(buf)) >= 0) {
                sb.append(buf, 0, n);
                if (sb.length() > 16_384) {
                    throw new IllegalArgumentException("Request body too large");
                }
            }
        }
        if (sb.isEmpty()) {
            return new JsonObject();
        }
        try {
            return JsonSupport.gson().fromJson(sb.toString(), JsonObject.class);
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid JSON body");
        }
    }

    private static double requiredCoord(JsonObject body, String field, boolean lat) {
        if (body == null || !body.has(field) || body.get(field).isJsonNull()) {
            throw new IllegalArgumentException(field + " is required");
        }
        double value = body.get(field).getAsDouble();
        if (lat && !InputValidator.isValidLatitude(value)) {
            throw new IllegalArgumentException(field + " is out of range");
        }
        if (!lat && !InputValidator.isValidLongitude(value)) {
            throw new IllegalArgumentException(field + " is out of range");
        }
        return value;
    }

    private static Double optionalCoord(JsonObject body, String field, boolean lat) {
        if (body == null || !body.has(field) || body.get(field).isJsonNull()) {
            return null;
        }
        return requiredCoord(body, field, lat);
    }

    private static void requireTripId(String tripId) {
        if (tripId == null || !tripId.matches("[0-9a-fA-F-]{36}")) {
            throw new IllegalArgumentException("Invalid trip id");
        }
    }

    private static String newToken() {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }
}
