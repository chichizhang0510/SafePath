package com.safepathjdbc.dao;

import com.safepathjdbc.model.StreetSegmentRisk;
import com.safepathjdbc.util.ConnectionManager;
import com.safepathjdbc.util.CoordinateConverter;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * use JDBC to query the segment risk from street_segment_risk + street_segments tables.
 */
public class StreetSegmentRiskDao {

    /**
     * find the nearest segment with risk score near the given coordinate.
     *
     * equivalent to the native SQL in Spring version StreetSegmentRiskRepository.findNearestSegment(...).
     *
     * @param lat latitude
     * @param lon longitude
     * @return the nearest segment risk record; if not found, return null
     */
     public StreetSegmentRisk findNearestSegment(double lat, double lon) throws SQLException {
        // Convert WGS84 (lat/lng) to State Plane coordinates
        double statePlaneX = CoordinateConverter.lngToStatePlaneX(lon);
        double statePlaneY = CoordinateConverter.latToStatePlaneY(lat);
        
        // Search within 5000 meters radius (expanded due to coordinate conversion uncertainty)
        double searchRadius = 5000.0;
        
        String sql =
            "SELECT r.unitid, r.risk_score, r.risk_label " +
            "FROM street_segment_risk r " +
            "JOIN street_segments s ON r.unitid = s.unitid " +
            "WHERE s.gis_mid_x BETWEEN ? - ? AND ? + ? " +
            "  AND s.gis_mid_y BETWEEN ? - ? AND ? + ? " +
            "ORDER BY ( " +
            "  POW(s.gis_mid_x - ?, 2) + POW(s.gis_mid_y - ?, 2) " +
            ") " +
            "LIMIT 1";

        try (Connection c = ConnectionManager.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {

            ps.setDouble(1, statePlaneX);
            ps.setDouble(2, searchRadius);
            ps.setDouble(3, statePlaneX);
            ps.setDouble(4, searchRadius);
            ps.setDouble(5, statePlaneY);
            ps.setDouble(6, searchRadius);
            ps.setDouble(7, statePlaneY);
            ps.setDouble(8, searchRadius);
            ps.setDouble(9, statePlaneX);
            ps.setDouble(10, statePlaneY);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    StreetSegmentRisk risk = new StreetSegmentRisk();
                    risk.setUnitid(rs.getString("unitid"));
                    double score = rs.getDouble("risk_score");
                    if (rs.wasNull()) {
                        risk.setRiskScore(null);
                    } else {
                        risk.setRiskScore(score);
                    }
                    risk.setRiskLabel(rs.getString("risk_label"));
                    return risk;
                }
            }
        }
        return null;
    }

     /**
      * find one segment (with joined street info) by unitid.
      */
     public StreetSegmentRisk findByUnitidWithStreet(String unitid) throws SQLException {
         String sql =
             "SELECT r.unitid, r.risk_score, r.risk_label, r.cluster_id, r.incident_density, " +
             "       r.night_fraction, r.last_90d_incidents, r.model_version, r.override_reason, " +
             "       s.onstreet, s.gis_mid_y, s.gis_mid_x " +
             "FROM street_segment_risk r " +
             "JOIN street_segments s ON r.unitid = s.unitid " +
             "WHERE r.unitid = ?";

         try (Connection c = ConnectionManager.getConnection();
              PreparedStatement ps = c.prepareStatement(sql)) {
             ps.setString(1, unitid);
             try (ResultSet rs = ps.executeQuery()) {
                 if (rs.next()) {
                     return mapFull(rs);
                 }
             }
         }
         return null;
     }

     /**
      * find all segments within bounding box (west/south/east/north).
      */
     public java.util.List<StreetSegmentRisk> findWithinBounds(double west, double south, double east, double north) throws SQLException {
         String sql =
             "SELECT r.unitid, r.risk_score, r.risk_label, r.cluster_id, r.incident_density, " +
             "       r.night_fraction, r.last_90d_incidents, r.model_version, r.override_reason, " +
             "       s.onstreet, s.gis_mid_y, s.gis_mid_x " +
             "FROM street_segment_risk r " +
             "JOIN street_segments s ON r.unitid = s.unitid " +
             "WHERE s.gis_mid_x BETWEEN ? AND ? " +
             "  AND s.gis_mid_y BETWEEN ? AND ?";

         java.util.List<StreetSegmentRisk> list = new java.util.ArrayList<>();
         try (Connection c = ConnectionManager.getConnection();
              PreparedStatement ps = c.prepareStatement(sql)) {
             ps.setDouble(1, west);
             ps.setDouble(2, east);
             ps.setDouble(3, south);
             ps.setDouble(4, north);

             try (ResultSet rs = ps.executeQuery()) {
                 while (rs.next()) {
                     list.add(mapFull(rs));
                 }
             }
         }
         return list;
     }

     private StreetSegmentRisk mapFull(ResultSet rs) throws SQLException {
         StreetSegmentRisk risk = new StreetSegmentRisk();
         risk.setUnitid(rs.getString("unitid"));

         double score = rs.getDouble("risk_score");
         if (rs.wasNull()) {
             risk.setRiskScore(null);
         } else {
             risk.setRiskScore(score);
         }
         risk.setRiskLabel(rs.getString("risk_label"));

         int clusterId = rs.getInt("cluster_id");
         if (!rs.wasNull()) risk.setClusterId(clusterId);

         double incidentDensity = rs.getDouble("incident_density");
         if (!rs.wasNull()) risk.setIncidentDensity(incidentDensity);

         double nightFraction = rs.getDouble("night_fraction");
         if (!rs.wasNull()) risk.setNightFraction(nightFraction);

         int last90 = rs.getInt("last_90d_incidents");
         if (!rs.wasNull()) risk.setLast90dIncidents(last90);

         risk.setModelVersion(rs.getString("model_version"));
         risk.setOverrideReason(rs.getString("override_reason"));

         risk.setStreetName(rs.getString("onstreet"));

         double lat = rs.getDouble("gis_mid_y");
         if (!rs.wasNull()) risk.setLatitude(lat);

         double lon = rs.getDouble("gis_mid_x");
         if (!rs.wasNull()) risk.setLongitude(lon);

         return risk;
     }
}
