package com.safepathjdbc.etl;

import com.opencsv.CSVReader;
import com.opencsv.CSVReaderBuilder;
import com.safepathjdbc.util.ConnectionManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;

public class RealTimeEtlProcessor implements EtlProcessor {

    private static final Logger log = LoggerFactory.getLogger(RealTimeEtlProcessor.class);

    @Override
    public EtlResult process(InputStream inputStream, int sourceId) throws Exception {
        int totalRows = 0;
        int insertedRows = 0;
        int invalidRows = 0;
        int duplicateRows = 0;

        try (CSVReader csvReader = new CSVReaderBuilder(
            new InputStreamReader(inputStream, StandardCharsets.UTF_8)).withSkipLines(1).build()) {

            String sql = "INSERT IGNORE INTO realtime_incidents " +
                "(incident_id, incident_type, event_datetime, address, latitude, longitude, report_location, source_id) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";

            try (Connection conn = ConnectionManager.getConnection();
                 PreparedStatement ps = conn.prepareStatement(sql)) {

                conn.setAutoCommit(false);
                int batchSize = 0;

                try {
                    String[] nextRecord;
                    while ((nextRecord = csvReader.readNext()) != null) {
                        totalRows++;
                        if (nextRecord.length < 7) {
                            invalidRows++;
                            continue;
                        }

                        String address = nextRecord[0];
                        String type = nextRecord[1];
                        String datetimeStr = nextRecord[2];
                        String latStr = nextRecord[3];
                        String lonStr = nextRecord[4];
                        String reportLoc = nextRecord[5];
                        String incidentId = nextRecord[6];

                        if (incidentId == null || incidentId.trim().isEmpty()) {
                            invalidRows++;
                            continue;
                        }

                        LocalDateTime eventTime = parseDate(datetimeStr);
                        Double lat = parseDouble(latStr);
                        Double lon = parseDouble(lonStr);
                        if (eventTime == null || lat == null || lon == null) {
                            invalidRows++;
                            continue;
                        }

                        ps.setString(1, incidentId.trim());
                        ps.setString(2, type);
                        ps.setTimestamp(3, Timestamp.valueOf(eventTime));
                        ps.setString(4, address);
                        ps.setDouble(5, lat);
                        ps.setDouble(6, lon);
                        ps.setString(7, reportLoc);
                        ps.setInt(8, sourceId);
                        ps.addBatch();
                        batchSize++;

                        if (batchSize % 1000 == 0) {
                            int[] results = ps.executeBatch();
                            for (int r : results) {
                                if (r > 0) {
                                    insertedRows++;
                                } else if (r == 0) {
                                    duplicateRows++;
                                } else if (r == java.sql.Statement.SUCCESS_NO_INFO) {
                                    insertedRows++;
                                }
                            }
                            conn.commit();
                            batchSize = 0;
                        }
                    }

                    if (batchSize > 0) {
                        int[] results = ps.executeBatch();
                        for (int r : results) {
                            if (r > 0) {
                                insertedRows++;
                            } else if (r == 0) {
                                duplicateRows++;
                            } else if (r == java.sql.Statement.SUCCESS_NO_INFO) {
                                insertedRows++;
                            }
                        }
                        conn.commit();
                    }
                } catch (Exception e) {
                    conn.rollback();
                    log.error("Realtime ETL failed; rolled back", e);
                    throw e;
                } finally {
                    conn.setAutoCommit(true);
                }
            }
        }

        return new EtlResult(totalRows, insertedRows, invalidRows, duplicateRows);
    }

    private LocalDateTime parseDate(String dateStr) {
        if (dateStr == null || dateStr.trim().isEmpty()) {
            return null;
        }
        String[] patterns = {
            "yyyy MMM dd HH:mm:ss",
            "yyyy MMM d HH:mm:ss",
            "yyyy MMM dd h:mm:ss a",
            "yyyy MMM d h:mm:ss a",
            "MM/dd/yyyy hh:mm:ss a",
            "MM/dd/yyyy HH:mm:ss",
            "yyyy-MM-dd HH:mm:ss",
            "MM/dd/yyyy h:mm:ss a",
            "M/d/yyyy h:mm:ss a",
            "M/d/yyyy H:mm:ss",
            "M/d/yyyy HH:mm:ss"
        };
        for (String pattern : patterns) {
            try {
                return LocalDateTime.parse(dateStr.trim(), DateTimeFormatter.ofPattern(pattern, Locale.US));
            } catch (DateTimeParseException ignored) {
                // try next
            }
        }
        try {
            return LocalDateTime.parse(dateStr.trim());
        } catch (Exception ex) {
            return null;
        }
    }

    private Double parseDouble(String str) {
        if (str == null || str.trim().isEmpty()) {
            return null;
        }
        try {
            return Double.parseDouble(str.trim());
        } catch (Exception e) {
            return null;
        }
    }
}
