package com.safepathjdbc.servlet;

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
import java.util.logging.Level;
import java.util.logging.Logger;

@WebServlet(urlPatterns = "/etl/*")
@MultipartConfig(maxFileSize = 25_000_000, maxRequestSize = 26_000_000, fileSizeThreshold = 1_000_000)
public class EtlServlet extends HttpServlet {
    private static final Logger LOG = Logger.getLogger(EtlServlet.class.getName());

    private final RealTimeEtlProcessor realTimeProcessor = new RealTimeEtlProcessor();
    private final SpdCrimeEtlProcessor spdCrimeProcessor = new SpdCrimeEtlProcessor();
    private final StreetSegmentEtlProcessor streetSegmentProcessor = new StreetSegmentEtlProcessor();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String pathInfo = req.getPathInfo();
        resp.setContentType("application/json");
        resp.setCharacterEncoding("UTF-8");

        if ("/realtime-911".equals(pathInfo)) {
            handleRealTimeEtl(req, resp);
        } else if ("/spd-crime".equals(pathInfo)) {
            handleSpdCrimeEtl(req, resp);
        } else if ("/street-segments".equals(pathInfo)) {
            handleStreetSegmentEtl(req, resp);
        } else {
            resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
            resp.getWriter().write("{\"error\":\"Endpoint not found\"}");
        }
    }

    private void handleSpdCrimeEtl(HttpServletRequest req, HttpServletResponse resp) throws IOException, ServletException {
        Part filePart = req.getPart("file");
        if (filePart == null) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            resp.getWriter().write("{\"error\":\"Missing file part\"}");
            return;
        }

        try (InputStream is = filePart.getInputStream()) {
            int sourceId = getOrCreateSource("SPD Crime Data");
            int etlId = createEtlRun(sourceId);

            // Note: We might want to pass etlId to processor in future, but interface is fixed for now.
            EtlResult result = spdCrimeProcessor.process(is, sourceId);
            
            // If result is SpdCrimeEtlResult, we can get more details
            updateEtlRun(etlId, result);

            StringBuilder json = new StringBuilder();
            json.append("{");
            json.append("\"status\":\"SUCCESS\",");
            json.append("\"etlId\":").append(etlId).append(",");
            json.append("\"dataType\":\"spd-crime\",");
            json.append("\"totalRows\":").append(result.getTotalRows()).append(",");
            json.append("\"invalidRows\":").append(result.getInvalidRows()).append(",");
            json.append("\"validRows\":").append(result.getTotalRows() - result.getInvalidRows()).append(",");
            
            if (result instanceof SpdCrimeEtlResult) {
                SpdCrimeEtlResult spdResult = (SpdCrimeEtlResult) result;
                int duplicateReports = result.getTotalRows() - result.getInvalidRows() - spdResult.getInsertedReports();
                
                json.append("\"insertedReports\":").append(spdResult.getInsertedReports()).append(",");
                json.append("\"insertedOffenses\":").append(spdResult.getInsertedOffenses()).append(",");
                json.append("\"duplicateReports\":").append(duplicateReports).append(",");
                json.append("\"newOffenseTypes\":").append(spdResult.getNewOffenseTypes()).append(",");
                json.append("\"totalInsertedRows\":").append(result.getInsertedRows()).append(",");
                
                // Success rate based on NEW reports inserted (not offenses, as reports are the main entity)
                json.append("\"newDataRate\":\"").append(String.format("%.2f", 
                    result.getTotalRows() > 0 ? (spdResult.getInsertedReports() * 100.0 / result.getTotalRows()) : 0))
                    .append("%\",");
                
                // Processing success rate (valid data that was processed without errors)
                json.append("\"processSuccessRate\":\"").append(String.format("%.2f", 
                    result.getTotalRows() > 0 ? ((result.getTotalRows() - result.getInvalidRows()) * 100.0 / result.getTotalRows()) : 0))
                    .append("%\"");
            } else {
                json.append("\"insertedRows\":").append(result.getInsertedRows());
            }
            
            json.append("}");
            resp.getWriter().write(json.toString());

        } catch (Exception e) {
            LOG.log(Level.SEVERE, "Unable to process SPD crime upload", e);
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write("{\"error\":\"Unable to process SPD crime upload\"}");
        }
    }

    private void handleRealTimeEtl(HttpServletRequest req, HttpServletResponse resp) throws IOException, ServletException {
        Part filePart = req.getPart("file");
        if (filePart == null) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            resp.getWriter().write("{\"error\":\"Missing file part\"}");
            return;
        }

        try (InputStream is = filePart.getInputStream()) {
            // 1. Create Source record (or find existing)
            int sourceId = getOrCreateSource("Seattle Real Time Fire 911");

            // 2. Create ETL Run record (start)
            int etlId = createEtlRun(sourceId);

            // 3. Process
            EtlResult result = realTimeProcessor.process(is, sourceId);

            // 4. Update ETL Run record (end)
            updateEtlRun(etlId, result);

            // 5. Response - Unified format with more details
            StringBuilder json = new StringBuilder();
            json.append("{");
            json.append("\"status\":\"SUCCESS\",");
            json.append("\"etlId\":").append(etlId).append(",");
            json.append("\"dataType\":\"realtime-911\",");
            json.append("\"totalRows\":").append(result.getTotalRows()).append(",");
            json.append("\"insertedRows\":").append(result.getInsertedRows()).append(",");
            json.append("\"duplicateRows\":").append(result.getDuplicateRows()).append(",");
            json.append("\"invalidRows\":").append(result.getInvalidRows()).append(",");
            json.append("\"validRows\":").append(result.getTotalRows() - result.getInvalidRows()).append(",");
            
            // New data rate - percentage of truly new data inserted
            json.append("\"newDataRate\":\"").append(String.format("%.2f", 
                result.getTotalRows() > 0 ? (result.getInsertedRows() * 100.0 / result.getTotalRows()) : 0))
                .append("%\",");
            
            // Processing success rate - percentage of valid data (excluding invalid rows)
            json.append("\"processSuccessRate\":\"").append(String.format("%.2f", 
                result.getTotalRows() > 0 ? ((result.getTotalRows() - result.getInvalidRows()) * 100.0 / result.getTotalRows()) : 0))
                .append("%\"");
            
            json.append("}");
            
            resp.getWriter().write(json.toString());

        } catch (Exception e) {
            LOG.log(Level.SEVERE, "Unable to process realtime upload", e);
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write("{\"error\":\"Unable to process realtime upload\"}");
        }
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
            ps.setInt(2, result.getInvalidRows()); // Assuming we added invalid_count column as per design doc
            ps.setInt(3, etlId);
            ps.executeUpdate();
        }
    }

    private void handleStreetSegmentEtl(HttpServletRequest req, HttpServletResponse resp) throws IOException, ServletException {
        Part filePart = req.getPart("file");
        if (filePart == null) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            resp.getWriter().write("{\"error\":\"Missing file part\"}");
            return;
        }

        try (InputStream is = filePart.getInputStream()) {
            int sourceId = getOrCreateSource("Seattle Street Segments Data");
            int etlId = createEtlRun(sourceId);

            EtlResult result = streetSegmentProcessor.process(is, sourceId);
            updateEtlRun(etlId, result);

            StringBuilder json = new StringBuilder();
            json.append("{");
            json.append("\"status\":\"SUCCESS\",");
            json.append("\"etlId\":").append(etlId).append(",");
            json.append("\"dataType\":\"street-segments\",");
            json.append("\"totalRows\":").append(result.getTotalRows()).append(",");
            json.append("\"insertedRows\":").append(result.getInsertedRows()).append(",");
            json.append("\"duplicateRows\":").append(result.getDuplicateRows()).append(",");
            json.append("\"invalidRows\":").append(result.getInvalidRows()).append(",");
            json.append("\"validRows\":").append(result.getTotalRows() - result.getInvalidRows()).append(",");
            json.append("\"newDataRate\":\"").append(String.format("%.2f", 
                result.getTotalRows() > 0 ? (result.getInsertedRows() * 100.0 / result.getTotalRows()) : 0))
                .append("%\",");
            json.append("\"processSuccessRate\":\"").append(String.format("%.2f", 
                result.getTotalRows() > 0 ? ((result.getTotalRows() - result.getInvalidRows()) * 100.0 / result.getTotalRows()) : 0))
                .append("%\"");
            json.append("}");
            
            resp.getWriter().write(json.toString());

        } catch (Exception e) {
            LOG.log(Level.SEVERE, "Unable to process street segment upload", e);
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write("{\"error\":\"Unable to process street segment upload\"}");
        }
    }

    private String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\b", "\\b")
                .replace("\f", "\\f")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }
}