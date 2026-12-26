package com.safepathjdbc.dao;

import com.safepathjdbc.config.AppConfig;
import com.safepathjdbc.model.StreetSegmentRisk;
import com.safepathjdbc.util.ConnectionManager;
import com.safepathjdbc.util.CoordinateConverter;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * JDBC access to street_segment_risk joined with street_segments.
 * Repository boundary owns CRS conversion: callers pass WGS84.
 */
public class StreetSegmentRiskDao {

    public StreetSegmentRisk findNearestSegment(double lat, double lon) throws SQLException {
        double statePlaneX = CoordinateConverter.lngToStatePlaneX(lon);
        double statePlaneY = CoordinateConverter.latToStatePlaneY(lat);
        double searchRadius = AppConfig.get().getInt("safepath.route.search-radius-meters", 5000);

        String sql =
            "SELECT r.unitid, r.risk_score, r.risk_label " +
            "FROM street_segment_risk r " +
            "JOIN street_segments s ON r.unitid = s.unitid " +
            "WHERE s.gis_mid_x BETWEEN ? - ? AND ? + ? " +
            "  AND s.gis_mid_y BETWEEN ? - ? AND ? + ? " +
            // Avoid POW() for H2/MySQL portability — squared Euclidean distance
            "ORDER BY ((s.gis_mid_x - ?) * (s.gis_mid_x - ?) + (s.gis_mid_y - ?) * (s.gis_mid_y - ?)) " +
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
            ps.setDouble(10, statePlaneX);
            ps.setDouble(11, statePlaneY);
            ps.setDouble(12, statePlaneY);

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
     * Find segments whose midpoints fall inside a WGS84 bounding box.
     */
    public List<StreetSegmentRisk> findWithinBounds(double westLng, double southLat, double eastLng, double northLat)
        throws SQLException {

        double[] sp = CoordinateConverter.wgs84BBoxToStatePlane(westLng, southLat, eastLng, northLat);
        double minX = sp[0];
        double minY = sp[1];
        double maxX = sp[2];
        double maxY = sp[3];

        String sql =
            "SELECT r.unitid, r.risk_score, r.risk_label, r.cluster_id, r.incident_density, " +
            "       r.night_fraction, r.last_90d_incidents, r.model_version, r.override_reason, " +
            "       s.onstreet, s.gis_mid_y, s.gis_mid_x " +
            "FROM street_segment_risk r " +
            "JOIN street_segments s ON r.unitid = s.unitid " +
            "WHERE s.gis_mid_x BETWEEN ? AND ? " +
            "  AND s.gis_mid_y BETWEEN ? AND ?";

        List<StreetSegmentRisk> list = new ArrayList<>();
        try (Connection c = ConnectionManager.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setDouble(1, minX);
            ps.setDouble(2, maxX);
            ps.setDouble(3, minY);
            ps.setDouble(4, maxY);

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
        if (!rs.wasNull()) {
            risk.setClusterId(clusterId);
        }

        double incidentDensity = rs.getDouble("incident_density");
        if (!rs.wasNull()) {
            risk.setIncidentDensity(incidentDensity);
        }

        double nightFraction = rs.getDouble("night_fraction");
        if (!rs.wasNull()) {
            risk.setNightFraction(nightFraction);
        }

        int last90 = rs.getInt("last_90d_incidents");
        if (!rs.wasNull()) {
            risk.setLast90dIncidents(last90);
        }

        risk.setModelVersion(rs.getString("model_version"));
        risk.setOverrideReason(rs.getString("override_reason"));
        risk.setStreetName(rs.getString("onstreet"));

        // gis_mid_* are State Plane — convert to WGS84 for API consumers
        double midY = rs.getDouble("gis_mid_y");
        boolean hasY = !rs.wasNull();
        double midX = rs.getDouble("gis_mid_x");
        boolean hasX = !rs.wasNull();
        if (hasY) {
            risk.setLatitude(CoordinateConverter.statePlaneYToLat(midY));
        }
        if (hasX) {
            risk.setLongitude(CoordinateConverter.statePlaneXToLng(midX));
        }

        return risk;
    }
}
