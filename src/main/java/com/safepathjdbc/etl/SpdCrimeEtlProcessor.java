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
import java.sql.ResultSet;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public class SpdCrimeEtlProcessor implements EtlProcessor {

    private static final Logger log = LoggerFactory.getLogger(SpdCrimeEtlProcessor.class);

    @Override
    public EtlResult process(InputStream inputStream, int sourceId) throws Exception {
        int totalRows = 0;
        int insertedReports = 0;
        int insertedOffenses = 0;
        int newOffenseTypes = 0;
        int invalidRows = 0;

        Set<String> existingOffenseTypes = new HashSet<>();
        Set<String> reportsQueuedThisBatch = new HashSet<>();

        try (Connection lookup = ConnectionManager.getConnection();
             Statement stmt = lookup.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT offense_code FROM offense_types")) {
            while (rs.next()) {
                existingOffenseTypes.add(rs.getString(1));
            }
        }

        try (CSVReader csvReader = new CSVReaderBuilder(
            new InputStreamReader(inputStream, StandardCharsets.UTF_8)).withSkipLines(1).build();
             Connection conn = ConnectionManager.getConnection();
             PreparedStatement psReport = conn.prepareStatement(
                 "INSERT IGNORE INTO crime_reports (report_number, report_datetime, precinct, sector, beat, " +
                     "mcpp_neighborhood, blurred_address, blurred_latitude, blurred_longitude, etl_id) " +
                     "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)");
             PreparedStatement psOffenseType = conn.prepareStatement(
                 "INSERT IGNORE INTO offense_types (offense_code, offense_name, offense_parent_group, " +
                     "group_a_b, crime_against_category) VALUES (?, ?, ?, ?, ?)");
             PreparedStatement psReportOffense = conn.prepareStatement(
                 "INSERT IGNORE INTO report_offenses (report_number, offense_code, offense_date, " +
                     "offense_start_time, offense_end_time, etl_id) VALUES (?, ?, ?, ?, ?, ?)")) {

            conn.setAutoCommit(false);
            int batchSize = 0;

            try {
                String[] nextRecord;
                while ((nextRecord = csvReader.readNext()) != null) {
                    totalRows++;
                    if (nextRecord.length < 17) {
                        invalidRows++;
                        continue;
                    }

                    String reportNumber = nextRecord[0];
                    String startDtStr = nextRecord[2];
                    String endDtStr = nextRecord[3];
                    String reportDtStr = nextRecord[4];
                    String groupAB = nextRecord[5];
                    String crimeAgainst = nextRecord[6];
                    String parentGroup = nextRecord[7];
                    String offenseName = nextRecord[8];
                    String offenseCode = nextRecord[9];
                    String precinct = nextRecord[10];
                    String sector = nextRecord[11];
                    String beat = nextRecord[12];
                    String mcpp = nextRecord[13];
                    String address = nextRecord[14];
                    String lonStr = nextRecord[15];
                    String latStr = nextRecord[16];

                    if (reportNumber == null || reportNumber.isBlank()
                        || offenseCode == null || offenseCode.isBlank()) {
                        invalidRows++;
                        continue;
                    }

                    if (!existingOffenseTypes.contains(offenseCode)) {
                        psOffenseType.setString(1, offenseCode);
                        psOffenseType.setString(2, offenseName);
                        psOffenseType.setString(3, parentGroup);
                        psOffenseType.setString(4, groupAB);
                        psOffenseType.setString(5, crimeAgainst);
                        psOffenseType.addBatch();
                        existingOffenseTypes.add(offenseCode);
                        newOffenseTypes++;
                    }

                    LocalDateTime reportTime = parseDate(reportDtStr);

                    if (reportsQueuedThisBatch.add(reportNumber)) {
                        Double lat = parseDouble(latStr);
                        Double lon = parseDouble(lonStr);
                        psReport.setString(1, reportNumber);
                        psReport.setTimestamp(2, reportTime != null ? Timestamp.valueOf(reportTime) : null);
                        psReport.setString(3, precinct);
                        psReport.setString(4, sector);
                        psReport.setString(5, beat);
                        psReport.setString(6, mcpp);
                        psReport.setString(7, address);
                        if (lat != null) {
                            psReport.setDouble(8, lat);
                        } else {
                            psReport.setNull(8, java.sql.Types.DOUBLE);
                        }
                        if (lon != null) {
                            psReport.setDouble(9, lon);
                        } else {
                            psReport.setNull(9, java.sql.Types.DOUBLE);
                        }
                        psReport.setNull(10, java.sql.Types.INTEGER);
                        psReport.addBatch();
                    }

                    LocalDateTime startTime = parseDate(startDtStr);
                    LocalDateTime endTime = parseDate(endDtStr);
                    psReportOffense.setString(1, reportNumber);
                    psReportOffense.setString(2, offenseCode);
                    Timestamp offenseDate = startTime != null
                        ? Timestamp.valueOf(startTime)
                        : (reportTime != null ? Timestamp.valueOf(reportTime) : Timestamp.valueOf(LocalDateTime.now()));
                    psReportOffense.setTimestamp(3, offenseDate);
                    psReportOffense.setTimestamp(4, startTime != null ? Timestamp.valueOf(startTime) : null);
                    psReportOffense.setTimestamp(5, endTime != null ? Timestamp.valueOf(endTime) : null);
                    psReportOffense.setNull(6, java.sql.Types.INTEGER);
                    psReportOffense.addBatch();

                    batchSize++;
                    if (batchSize % 1000 == 0) {
                        int[] counts = flush(conn, psOffenseType, psReport, psReportOffense);
                        insertedReports += counts[0];
                        insertedOffenses += counts[1];
                        reportsQueuedThisBatch.clear();
                        batchSize = 0;
                    }
                }

                if (batchSize > 0) {
                    int[] counts = flush(conn, psOffenseType, psReport, psReportOffense);
                    insertedReports += counts[0];
                    insertedOffenses += counts[1];
                }
            } catch (Exception e) {
                conn.rollback();
                log.error("SPD crime ETL failed; rolled back", e);
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        }

        return new SpdCrimeEtlResult(
            totalRows,
            insertedReports + insertedOffenses,
            invalidRows,
            insertedReports,
            insertedOffenses,
            newOffenseTypes);
    }

    private static int[] flush(Connection conn,
                               PreparedStatement psOffenseType,
                               PreparedStatement psReport,
                               PreparedStatement psReportOffense) throws Exception {
        psOffenseType.executeBatch();
        int insertedReports = 0;
        int insertedOffenses = 0;
        for (int r : psReport.executeBatch()) {
            if (r > 0) {
                insertedReports++;
            }
        }
        for (int r : psReportOffense.executeBatch()) {
            if (r > 0 || r == Statement.SUCCESS_NO_INFO) {
                insertedOffenses++;
            }
        }
        conn.commit();
        return new int[] {insertedReports, insertedOffenses};
    }

    private LocalDateTime parseDate(String dateStr) {
        if (dateStr == null || dateStr.trim().isEmpty()) {
            return null;
        }
        try {
            return LocalDateTime.parse(dateStr.trim(),
                DateTimeFormatter.ofPattern("MM/dd/yyyy hh:mm:ss a", Locale.US));
        } catch (DateTimeParseException e) {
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
