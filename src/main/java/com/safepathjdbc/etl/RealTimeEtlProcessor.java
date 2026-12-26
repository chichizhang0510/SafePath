package com.safepathjdbc.etl;

import com.opencsv.CSVReader;
import com.opencsv.CSVReaderBuilder;
import com.safepathjdbc.util.ConnectionManager;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;

public class RealTimeEtlProcessor implements EtlProcessor {

    @Override
    public EtlResult process(InputStream inputStream, int sourceId) throws Exception {
        int totalRows = 0;
        int insertedRows = 0;
        int invalidRows = 0;
        int duplicateRows = 0;  // Track duplicates

        // Assuming the first line is header and skipping it
        try (CSVReader csvReader = new CSVReaderBuilder(new InputStreamReader(inputStream)).withSkipLines(1).build()) {
            String[] nextRecord;
            
            // Using INSERT IGNORE to handle duplicates (requires H2 in MySQL mode or MySQL)
            String sql = "INSERT IGNORE INTO realtime_incidents (incident_id, incident_type, event_datetime, address, latitude, longitude, report_location, source_id) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
            
            try (Connection conn = ConnectionManager.getConnection();
                 PreparedStatement ps = conn.prepareStatement(sql)) {
                
                conn.setAutoCommit(false);
                boolean ok = false;
                try {
                
                int batchSize = 0;
                
                while ((nextRecord = csvReader.readNext()) != null) {
                    totalRows++;
                    
                    // Actual column order: Address, Type, Datetime, Latitude, Longitude, Report_Lo, Incident Number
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

                    ps.setString(1, incidentId);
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
                            // 1 means inserted, 0 means ignored (duplicate), Statement.SUCCESS_NO_INFO (-2) means success but count unknown
                            if (r > 0 || r == -2) {
                                insertedRows++;
                            } else if (r == 0) {
                                duplicateRows++;
                            }
                        }
                        conn.commit();
                        batchSize = 0;
                    }
                }
                
                if (batchSize > 0) {
                    int[] results = ps.executeBatch();
                    for (int r : results) {
                        if (r > 0 || r == -2) {
                            insertedRows++;
                        } else if (r == 0) {
                            duplicateRows++;
                        }
                    }
                    conn.commit();
                }
                    ok = true;
                } catch (Exception ex) {
                    try { conn.rollback(); } catch (Exception ignore) {}
                    throw ex;
                } finally {
                    if (!ok) {
                        try { conn.rollback(); } catch (Exception ignore) {}
                    } else {
                        try { conn.setAutoCommit(true); } catch (Exception ignore) {}
                    }
                }
            }
        }

        return new EtlResult(totalRows, insertedRows, invalidRows, duplicateRows);
    }

    private LocalDateTime parseDate(String dateStr) {
        if (dateStr == null || dateStr.trim().isEmpty()) return null;
        
        // Try multiple common date formats
        String[] patterns = {
            "yyyy MMM dd HH:mm:ss",    // 2025 Nov 15 14:30:00
            "yyyy MMM d HH:mm:ss",     // 2025 Nov 5 14:30:00
            "yyyy MMM dd h:mm:ss a",   // 2025 Nov 15 2:30:00 PM
            "yyyy MMM d h:mm:ss a",    // 2025 Nov 5 2:30:00 PM
            "MM/dd/yyyy hh:mm:ss a",   // 11/26/2025 02:30:00 PM
            "MM/dd/yyyy HH:mm:ss",     // 11/26/2025 14:30:00
            "yyyy-MM-dd HH:mm:ss",     // 2025-11-26 14:30:00
            "MM/dd/yyyy h:mm:ss a",    // 11/26/2025 2:30:00 PM
            "M/d/yyyy h:mm:ss a",      // 1/5/2025 2:30:00 PM
            "M/d/yyyy H:mm:ss",        // 1/5/2025 14:30:00
            "M/d/yyyy HH:mm:ss"        // 1/5/2025 14:30:00
        };
        
        for (String pattern : patterns) {
            try {
                DateTimeFormatter formatter = DateTimeFormatter.ofPattern(pattern, Locale.US);
                return LocalDateTime.parse(dateStr, formatter);
            } catch (DateTimeParseException e) {
                // Try next pattern
            }
        }
        
        // Try ISO format
        try {
            return LocalDateTime.parse(dateStr);
        } catch (Exception ex) {
            return null;
        }
    }

    private Double parseDouble(String str) {
        if (str == null || str.trim().isEmpty()) return null;
        try {
            return Double.parseDouble(str);
        } catch (Exception e) {
            return null;
        }
    }
}