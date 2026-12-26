package com.safepathjdbc.servlet;

import com.safepathjdbc.api.JsonResponses;
import com.safepathjdbc.etl.EtlResult;
import com.safepathjdbc.etl.RealTimeEtlProcessor;
import com.safepathjdbc.etl.SpdCrimeEtlProcessor;
import com.safepathjdbc.etl.SpdCrimeEtlResult;
import com.safepathjdbc.etl.StreetSegmentEtlProcessor;
import com.safepathjdbc.util.ConnectionManager;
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
import java.util.Locale;
import java.util.Map;

@WebServlet(urlPatterns = "/etl/*")
@MultipartConfig(
    maxFileSize = 52_428_800L,
    maxRequestSize = 57_671_680L,
    fileSizeThreshold = 1_048_576
)
public class EtlServlet extends HttpServlet {

    private final RealTimeEtlProcessor realTimeProcessor = new RealTimeEtlProcessor();
    private final SpdCrimeEtlProcessor spdCrimeProcessor = new SpdCrimeEtlProcessor();
    private final StreetSegmentEtlProcessor streetSegmentProcessor = new StreetSegmentEtlProcessor();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String pathInfo = req.getPathInfo();
        if ("/realtime-911".equals(pathInfo)) {
            handleUpload(req, resp, "realtime-911", "Seattle Real Time Fire 911", realTimeProcessor);
        } else if ("/spd-crime".equals(pathInfo)) {
            handleUpload(req, resp, "spd-crime", "SPD Crime Data", spdCrimeProcessor);
        } else if ("/street-segments".equals(pathInfo)) {
            handleUpload(req, resp, "street-segments", "Seattle Street Segments Data", streetSegmentProcessor);
        } else {
            JsonResponses.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Endpoint not found");
        }
    }

    private void handleUpload(HttpServletRequest req,
                              HttpServletResponse resp,
                              String dataType,
                              String sourceName,
                              com.safepathjdbc.etl.EtlProcessor processor) throws IOException, ServletException {
        Part filePart = req.getPart("file");
        if (filePart == null) {
            JsonResponses.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Missing file part");
            return;
        }
        String submitted = filePart.getSubmittedFileName();
        if (submitted == null || !submitted.toLowerCase(Locale.ROOT).endsWith(".csv")) {
            JsonResponses.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Only .csv uploads are accepted");
            return;
        }

        try (InputStream is = filePart.getInputStream()) {
            int sourceId = getOrCreateSource(sourceName);
            int etlId = createEtlRun(sourceId);
            EtlResult result = processor.process(is, sourceId);
            updateEtlRun(etlId, result);

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("status", "SUCCESS");
            body.put("etlId", etlId);
            body.put("dataType", dataType);
            body.put("totalRows", result.getTotalRows());
            body.put("invalidRows", result.getInvalidRows());
            body.put("validRows", result.getTotalRows() - result.getInvalidRows());
            body.put("insertedRows", result.getInsertedRows());
            body.put("duplicateRows", result.getDuplicateRows());
            body.put("newDataRate", String.format(Locale.US, "%.2f%%",
                result.getTotalRows() > 0 ? (result.getInsertedRows() * 100.0 / result.getTotalRows()) : 0));
            body.put("processSuccessRate", String.format(Locale.US, "%.2f%%",
                result.getTotalRows() > 0
                    ? ((result.getTotalRows() - result.getInvalidRows()) * 100.0 / result.getTotalRows()) : 0));

            if (result instanceof SpdCrimeEtlResult spd) {
                int duplicateReports = result.getTotalRows() - result.getInvalidRows() - spd.getInsertedReports();
                body.put("insertedReports", spd.getInsertedReports());
                body.put("insertedOffenses", spd.getInsertedOffenses());
                body.put("duplicateReports", Math.max(0, duplicateReports));
                body.put("newOffenseTypes", spd.getNewOffenseTypes());
            }

            JsonResponses.writeJson(resp, HttpServletResponse.SC_OK, body);
        } catch (Exception e) {
            JsonResponses.writeServerError(resp, "ETL processing failed", e);
        }
    }

    private int getOrCreateSource(String sourceName) throws Exception {
        String selectSql = "SELECT source_id FROM sources WHERE source_name = ?";
        String insertSql = "INSERT INTO sources (source_name, created_at) VALUES (?, ?)";
        try (Connection conn = ConnectionManager.getConnection()) {
            try (PreparedStatement ps = conn.prepareStatement(selectSql)) {
                ps.setString(1, sourceName);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return rs.getInt(1);
                    }
                }
            }
            try (PreparedStatement ps = conn.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, sourceName);
                ps.setTimestamp(2, Timestamp.valueOf(LocalDateTime.now()));
                ps.executeUpdate();
                try (ResultSet rs = ps.getGeneratedKeys()) {
                    if (rs.next()) {
                        return rs.getInt(1);
                    }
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
                if (rs.next()) {
                    return rs.getInt(1);
                }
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
