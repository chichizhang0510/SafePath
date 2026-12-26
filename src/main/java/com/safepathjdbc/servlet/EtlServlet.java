package com.safepathjdbc.servlet;

import com.safepathjdbc.config.AppContext;
import com.safepathjdbc.etl.EtlResult;
import com.safepathjdbc.etl.RealTimeEtlProcessor;
import com.safepathjdbc.etl.SpdCrimeEtlProcessor;
import com.safepathjdbc.etl.SpdCrimeEtlResult;
import com.safepathjdbc.etl.StreetSegmentEtlProcessor;
import com.safepathjdbc.util.ConnectionManager;
import com.safepathjdbc.web.AdminAuth;
import com.safepathjdbc.web.JsonResponses;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.MultipartConfig;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Part;

import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@WebServlet(urlPatterns = "/etl/*")
@MultipartConfig(
    maxFileSize = 52_428_800L,
    maxRequestSize = 54_525_952L,
    fileSizeThreshold = 1_048_576
)
public class EtlServlet extends HttpServlet {

    private final RealTimeEtlProcessor realTimeProcessor = new RealTimeEtlProcessor();
    private final SpdCrimeEtlProcessor spdCrimeProcessor = new SpdCrimeEtlProcessor();
    private final StreetSegmentEtlProcessor streetSegmentProcessor = new StreetSegmentEtlProcessor();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        if (!AdminAuth.requireAdmin(req, resp)) {
            return;
        }

        String pathInfo = req.getPathInfo();
        if ("/realtime-911".equals(pathInfo)) {
            handleRealTimeEtl(req, resp);
        } else if ("/spd-crime".equals(pathInfo)) {
            handleSpdCrimeEtl(req, resp);
        } else if ("/street-segments".equals(pathInfo)) {
            handleStreetSegmentEtl(req, resp);
        } else {
            JsonResponses.writeNotFound(resp, "Endpoint not found");
        }
    }

    private void handleSpdCrimeEtl(HttpServletRequest req, HttpServletResponse resp) throws IOException, ServletException {
        Part filePart = req.getPart("file");
        if (filePart == null) {
            JsonResponses.writeBadRequest(resp, "Missing file part");
            return;
        }
        if (!enforceSize(filePart, resp)) return;

        try (InputStream is = filePart.getInputStream()) {
            int sourceId = getOrCreateSource("SPD Crime Data");
            int etlId = createEtlRun(sourceId);
            EtlResult result = spdCrimeProcessor.process(is, sourceId);
            updateEtlRun(etlId, result);

            Map<String, Object> json = baseResult("spd-crime", etlId, result);
            if (result instanceof SpdCrimeEtlResult spdResult) {
                int duplicateReports = result.getTotalRows() - result.getInvalidRows() - spdResult.getInsertedReports();
                json.put("insertedReports", spdResult.getInsertedReports());
                json.put("insertedOffenses", spdResult.getInsertedOffenses());
                json.put("duplicateReports", Math.max(0, duplicateReports));
                json.put("newOffenseTypes", spdResult.getNewOffenseTypes());
                json.put("totalInsertedRows", result.getInsertedRows());
                json.put("newDataRate", pct(spdResult.getInsertedReports(), result.getTotalRows()));
                json.put("processSuccessRate", pct(result.getTotalRows() - result.getInvalidRows(), result.getTotalRows()));
            } else {
                json.put("insertedRows", result.getInsertedRows());
            }
            JsonResponses.writeJson(resp, HttpServletResponse.SC_OK, json);
        } catch (Exception e) {
            JsonResponses.writeServerError(resp, "SPD crime ETL failed", e);
        }
    }

    private void handleRealTimeEtl(HttpServletRequest req, HttpServletResponse resp) throws IOException, ServletException {
        Part filePart = req.getPart("file");
        if (filePart == null) {
            JsonResponses.writeBadRequest(resp, "Missing file part");
            return;
        }
        if (!enforceSize(filePart, resp)) return;

        try (InputStream is = filePart.getInputStream()) {
            int sourceId = getOrCreateSource("Seattle Real Time Fire 911");
            int etlId = createEtlRun(sourceId);
            EtlResult result = realTimeProcessor.process(is, sourceId);
            updateEtlRun(etlId, result);

            Map<String, Object> json = baseResult("realtime-911", etlId, result);
            json.put("insertedRows", result.getInsertedRows());
            json.put("duplicateRows", result.getDuplicateRows());
            json.put("newDataRate", pct(result.getInsertedRows(), result.getTotalRows()));
            json.put("processSuccessRate", pct(result.getTotalRows() - result.getInvalidRows(), result.getTotalRows()));
            JsonResponses.writeJson(resp, HttpServletResponse.SC_OK, json);
        } catch (Exception e) {
            JsonResponses.writeServerError(resp, "Realtime ETL failed", e);
        }
    }

    private void handleStreetSegmentEtl(HttpServletRequest req, HttpServletResponse resp) throws IOException, ServletException {
        Part filePart = req.getPart("file");
        if (filePart == null) {
            JsonResponses.writeBadRequest(resp, "Missing file part");
            return;
        }
        if (!enforceSize(filePart, resp)) return;

        try (InputStream is = filePart.getInputStream()) {
            int sourceId = getOrCreateSource("Seattle Street Segments Data");
            int etlId = createEtlRun(sourceId);
            EtlResult result = streetSegmentProcessor.process(is, sourceId);
            updateEtlRun(etlId, result);

            Map<String, Object> json = baseResult("street-segments", etlId, result);
            json.put("insertedRows", result.getInsertedRows());
            json.put("duplicateRows", result.getDuplicateRows());
            json.put("newDataRate", pct(result.getInsertedRows(), result.getTotalRows()));
            json.put("processSuccessRate", pct(result.getTotalRows() - result.getInvalidRows(), result.getTotalRows()));
            JsonResponses.writeJson(resp, HttpServletResponse.SC_OK, json);

            // Refresh spatial index after street geometry changes
            AppContext.from(getServletContext()).refreshRiskIndex();
        } catch (Exception e) {
            JsonResponses.writeServerError(resp, "Street segment ETL failed", e);
        }
    }

    private boolean enforceSize(Part filePart, HttpServletResponse resp) throws IOException {
        long max = AppContext.from(getServletContext()).config().etlMaxFileBytes();
        if (filePart.getSize() > max) {
            JsonResponses.writeBadRequest(resp, "File exceeds maximum allowed size");
            return false;
        }
        return true;
    }

    private Map<String, Object> baseResult(String dataType, int etlId, EtlResult result) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("status", "SUCCESS");
        json.put("etlId", etlId);
        json.put("dataType", dataType);
        json.put("totalRows", result.getTotalRows());
        json.put("invalidRows", result.getInvalidRows());
        json.put("validRows", result.getTotalRows() - result.getInvalidRows());
        return json;
    }

    private static String pct(int num, int den) {
        return String.format("%.2f%%", den > 0 ? (num * 100.0 / den) : 0.0);
    }

    private int getOrCreateSource(String sourceName) throws Exception {
        String selectSql = "SELECT source_id FROM sources WHERE source_name = ?";
        String insertSql = "INSERT INTO sources (source_name, created_at) VALUES (?, ?)";

        try (Connection conn = ConnectionManager.getConnection()) {
            try (PreparedStatement ps = conn.prepareStatement(selectSql)) {
                ps.setString(1, sourceName);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) return rs.getInt(1);
                }
            }

            try (PreparedStatement ps = conn.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, sourceName);
                ps.setTimestamp(2, Timestamp.valueOf(LocalDateTime.now()));
                ps.executeUpdate();
                try (ResultSet rs = ps.getGeneratedKeys()) {
                    if (rs.next()) return rs.getInt(1);
                }
            }
        }
        throw new Exception("Failed to get or create source");
    }

    private int createEtlRun(int sourceId) throws Exception {
        String sql = "INSERT INTO etl_runs (source_id, run_time) VALUES (?, ?)";
        try (Connection conn = ConnectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, sourceId);
            ps.setTimestamp(2, Timestamp.valueOf(LocalDateTime.now()));
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) return rs.getInt(1);
            }
        }
        throw new Exception("Failed to create ETL run");
    }

    private void updateEtlRun(int etlId, EtlResult result) throws Exception {
        String sql = "UPDATE etl_runs SET record_count = ?, invalid_count = ? WHERE etl_id = ?";
        try (Connection conn = ConnectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, result.getTotalRows());
            ps.setInt(2, result.getInvalidRows());
            ps.setInt(3, etlId);
            ps.executeUpdate();
        }
    }
}
