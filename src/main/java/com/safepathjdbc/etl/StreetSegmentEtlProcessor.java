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

public class StreetSegmentEtlProcessor implements EtlProcessor {

    private static final Logger log = LoggerFactory.getLogger(StreetSegmentEtlProcessor.class);

    @Override
    public EtlResult process(InputStream inputStream, int sourceId) throws Exception {
        int totalRows = 0;
        int insertedRows = 0;
        int invalidRows = 0;
        int duplicateRows = 0;

        try (CSVReader csvReader = new CSVReaderBuilder(
            new InputStreamReader(inputStream, StandardCharsets.UTF_8)).withSkipLines(1).build()) {

            String insertIntersectionSql = "INSERT IGNORE INTO intersections (intkey, name) VALUES (?, ?)";
            String insertSegmentSql = "INSERT IGNORE INTO street_segments " +
                "(unitid, onstreet, speedlimit, artclass, status, seglength, surfacewidth, " +
                "slope_pct, owner, oneway, flow, gis_mid_x, gis_mid_y, start_intkey, end_intkey) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

            try (Connection conn = ConnectionManager.getConnection();
                 PreparedStatement psIntersection = conn.prepareStatement(insertIntersectionSql);
                 PreparedStatement ps = conn.prepareStatement(insertSegmentSql)) {

                conn.setAutoCommit(false);
                int batchSize = 0;

                try {
                    String[] nextRecord;
                    while ((nextRecord = csvReader.readNext()) != null) {
                        totalRows++;
                        if (nextRecord.length < 16) {
                            invalidRows++;
                            continue;
                        }

                        try {
                            String unitid = nextRecord[0];
                            String segLengthStr = nextRecord[2];
                            String artClassStr = nextRecord[3];
                            String speedLimitStr = nextRecord[4];
                            String status = nextRecord[5];
                            String surfaceWidthStr = nextRecord[6];
                            String slopePctStr = nextRecord[7];
                            String owner = nextRecord[8];
                            String oneway = nextRecord[9];
                            String flow = nextRecord[10];
                            String onstreet = nextRecord[11];
                            String startIntkey = nextRecord[12];
                            String endIntkey = nextRecord[13];
                            String gisMidXStr = nextRecord[14];
                            String gisMidYStr = nextRecord[15];

                            if (unitid == null || unitid.trim().isEmpty()) {
                                invalidRows++;
                                continue;
                            }

                            // Stub intersections so FK-enabled schemas accept segment rows
                            if (startIntkey != null && !startIntkey.isBlank()) {
                                psIntersection.setString(1, startIntkey.trim());
                                psIntersection.setString(2, startIntkey.trim());
                                psIntersection.addBatch();
                            }
                            if (endIntkey != null && !endIntkey.isBlank()) {
                                psIntersection.setString(1, endIntkey.trim());
                                psIntersection.setString(2, endIntkey.trim());
                                psIntersection.addBatch();
                            }

                            Integer seglength = parseInteger(segLengthStr);
                            Integer artclass = parseInteger(artClassStr);
                            Integer speedlimit = parseInteger(speedLimitStr);
                            Integer surfacewidth = parseInteger(surfaceWidthStr);
                            Double slopePct = parseDouble(slopePctStr);
                            Double gisMidX = parseDouble(gisMidXStr);
                            Double gisMidY = parseDouble(gisMidYStr);

                            ps.setString(1, unitid.trim());
                            ps.setString(2, onstreet);
                            if (speedlimit != null) {
                                ps.setInt(3, speedlimit);
                            } else {
                                ps.setNull(3, java.sql.Types.INTEGER);
                            }
                            if (artclass != null) {
                                ps.setInt(4, artclass);
                            } else {
                                ps.setNull(4, java.sql.Types.INTEGER);
                            }
                            ps.setString(5, status);
                            if (seglength != null) {
                                ps.setInt(6, seglength);
                            } else {
                                ps.setNull(6, java.sql.Types.INTEGER);
                            }
                            if (surfacewidth != null) {
                                ps.setInt(7, surfacewidth);
                            } else {
                                ps.setNull(7, java.sql.Types.INTEGER);
                            }
                            if (slopePct != null) {
                                ps.setDouble(8, slopePct);
                            } else {
                                ps.setNull(8, java.sql.Types.DOUBLE);
                            }
                            ps.setString(9, owner);
                            ps.setString(10, oneway != null && !oneway.isEmpty() ? oneway.substring(0, 1) : null);
                            ps.setString(11, flow);
                            if (gisMidX != null) {
                                ps.setDouble(12, gisMidX);
                            } else {
                                ps.setNull(12, java.sql.Types.DOUBLE);
                            }
                            if (gisMidY != null) {
                                ps.setDouble(13, gisMidY);
                            } else {
                                ps.setNull(13, java.sql.Types.DOUBLE);
                            }
                            ps.setString(14, startIntkey != null && !startIntkey.isBlank() ? startIntkey.trim() : null);
                            ps.setString(15, endIntkey != null && !endIntkey.isBlank() ? endIntkey.trim() : null);

                            ps.addBatch();
                            batchSize++;

                            if (batchSize % 1000 == 0) {
                                psIntersection.executeBatch();
                                int[] results = ps.executeBatch();
                                for (int r : results) {
                                    if (r > 0 || r == java.sql.Statement.SUCCESS_NO_INFO) {
                                        insertedRows++;
                                    } else if (r == 0) {
                                        duplicateRows++;
                                    }
                                }
                                conn.commit();
                                batchSize = 0;
                            }
                        } catch (Exception rowEx) {
                            invalidRows++;
                            log.warn("Skipping street segment row: {}", rowEx.getMessage());
                        }
                    }

                    if (batchSize > 0) {
                        psIntersection.executeBatch();
                        int[] results = ps.executeBatch();
                        for (int r : results) {
                            if (r > 0 || r == java.sql.Statement.SUCCESS_NO_INFO) {
                                insertedRows++;
                            } else if (r == 0) {
                                duplicateRows++;
                            }
                        }
                        conn.commit();
                    }
                } catch (Exception e) {
                    conn.rollback();
                    log.error("Street segment ETL failed; rolled back", e);
                    throw e;
                } finally {
                    conn.setAutoCommit(true);
                }
            }
        }

        return new EtlResult(totalRows, insertedRows, invalidRows, duplicateRows);
    }

    private Integer parseInteger(String str) {
        if (str == null || str.trim().isEmpty()) {
            return null;
        }
        try {
            return Integer.parseInt(str.trim());
        } catch (Exception e) {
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
