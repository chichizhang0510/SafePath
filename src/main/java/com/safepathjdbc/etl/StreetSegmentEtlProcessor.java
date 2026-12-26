package com.safepathjdbc.etl;

import com.opencsv.CSVReader;
import com.opencsv.CSVReaderBuilder;
import com.safepathjdbc.util.ConnectionManager;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.sql.Connection;
import java.sql.PreparedStatement;

public class StreetSegmentEtlProcessor implements EtlProcessor {

    @Override
    public EtlResult process(InputStream inputStream, int sourceId) throws Exception {
        int totalRows = 0;
        int insertedRows = 0;
        int invalidRows = 0;
        int duplicateRows = 0;

        try (CSVReader csvReader = new CSVReaderBuilder(new InputStreamReader(inputStream)).withSkipLines(1).build()) {
            String[] nextRecord;
            
            // 插入街道段数据
            String insertSegmentSql = "INSERT IGNORE INTO street_segments " +
                "(unitid, onstreet, speedlimit, artclass, status, seglength, surfacewidth, " +
                "slope_pct, owner, oneway, flow, gis_mid_x, gis_mid_y, start_intkey, end_intkey) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
            
            try (Connection conn = ConnectionManager.getConnection();
                 PreparedStatement ps = conn.prepareStatement(insertSegmentSql)) {
                
                conn.setAutoCommit(false);
                boolean ok = false;
                try {
                int batchSize = 0;
                
                while ((nextRecord = csvReader.readNext()) != null) {
                    totalRows++;
                    
                    // 根据你的CSV格式调整列索引
                    // 预期列: UNITID, OBJECTID, SEGLENGTH, ARTCLASS, SPEEDLIMIT, STATUS, SURFACEWIDTH, 
                    // SLOPE_PCT, OWNER, ONEWAY, FLOW, ONSTREET, START_INTKEY, END_INTKEY, GIS_MID_X, GIS_MID_Y
                    
                    if (nextRecord.length < 16) {
                        invalidRows++;
                        continue;
                    }

                    try {
                        String unitid = nextRecord[0];
                        // String objectid = nextRecord[1]; // 不需要存储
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

                        Integer seglength = parseInteger(segLengthStr);
                        Integer artclass = parseInteger(artClassStr);
                        Integer speedlimit = parseInteger(speedLimitStr);
                        Integer surfacewidth = parseInteger(surfaceWidthStr);
                        Double slopePct = parseDouble(slopePctStr);
                        Double gisMidX = parseDouble(gisMidXStr);
                        Double gisMidY = parseDouble(gisMidYStr);

                        ps.setString(1, unitid);
                        ps.setString(2, onstreet);
                        if (speedlimit != null) ps.setInt(3, speedlimit); else ps.setNull(3, java.sql.Types.INTEGER);
                        if (artclass != null) ps.setInt(4, artclass); else ps.setNull(4, java.sql.Types.INTEGER);
                        ps.setString(5, status);
                        if (seglength != null) ps.setInt(6, seglength); else ps.setNull(6, java.sql.Types.INTEGER);
                        if (surfacewidth != null) ps.setInt(7, surfacewidth); else ps.setNull(7, java.sql.Types.INTEGER);
                        if (slopePct != null) ps.setDouble(8, slopePct); else ps.setNull(8, java.sql.Types.DOUBLE);
                        ps.setString(9, owner);
                        ps.setString(10, oneway != null && oneway.length() > 0 ? oneway.substring(0, 1) : null);
                        ps.setString(11, flow);
                        if (gisMidX != null) ps.setDouble(12, gisMidX); else ps.setNull(12, java.sql.Types.DOUBLE);
                        if (gisMidY != null) ps.setDouble(13, gisMidY); else ps.setNull(13, java.sql.Types.DOUBLE);
                        ps.setString(14, startIntkey != null && !startIntkey.isEmpty() ? startIntkey : null);
                        ps.setString(15, endIntkey != null && !endIntkey.isEmpty() ? endIntkey : null);
                        
                        ps.addBatch();
                        batchSize++;
                        
                        if (batchSize % 1000 == 0) {
                            int[] results = ps.executeBatch();
                            for (int r : results) {
                                if (r > 0 || r == -2) {
                                    insertedRows++;
                                } else if (r == 0) {
                                    duplicateRows++;
                                }
                            }
                            conn.commit();
                            batchSize = 0;
                        }
                    } catch (Exception e) {
                        invalidRows++;
                        System.err.println("Error processing row: " + e.getMessage());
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

    private Integer parseInteger(String str) {
        if (str == null || str.trim().isEmpty()) return null;
        try {
            return Integer.parseInt(str.trim());
        } catch (Exception e) {
            return null;
        }
    }

    private Double parseDouble(String str) {
        if (str == null || str.trim().isEmpty()) return null;
        try {
            return Double.parseDouble(str.trim());
        } catch (Exception e) {
            return null;
        }
    }
}

