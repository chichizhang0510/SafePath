package com.safepathjdbc.dao;

import com.safepathjdbc.geo.CoordinateConverter;
import com.safepathjdbc.geo.SegmentPoint;
import com.safepathjdbc.model.StreetSegmentRisk;
import com.safepathjdbc.util.ConnectionManager;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * JDBC repository for street segment risk + street geometry midpoints.
 */
public class StreetSegmentRiskDao {

    private final DataSource dataSource;

    public StreetSegmentRiskDao() {
        this(null);
    }

    public StreetSegmentRiskDao(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    private Connection connection() throws SQLException {
        return dataSource != null ? dataSource.getConnection() : ConnectionManager.getConnection();
    }

    /**
     * Load all segment midpoints with risk for the in-memory spatial index.
     */
    public List<SegmentPoint> loadAllSegmentPoints() throws SQLException {
        String sql =
            "SELECT r.unitid, r.risk_score, r.risk_label, s.gis_mid_x, s.gis_mid_y " +
            "FROM street_segment_risk r " +
            "JOIN street_segments s ON r.unitid = s.unitid " +
            "WHERE s.gis_mid_x IS NOT NULL AND s.gis_mid_y IS NOT NULL";

        List<SegmentPoint> out = new ArrayList<>();
        try (Connection c = connection();
             PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                double score = rs.getDouble("risk_score");
                Double riskScore = rs.wasNull() ? null : score;
                out.add(new SegmentPoint(
                    rs.getString("unitid"),
                    rs.getDouble("gis_mid_x"),
                    rs.getDouble("gis_mid_y"),
                    riskScore,
                    rs.getString("risk_label")
                ));
            }
        }
        return out;
    }

    /**
     * Fallback SQL nearest-neighbor (prefer {@link com.safepathjdbc.geo.SegmentRiskIndex}).
     */
    public StreetSegmentRisk findNearestSegment(double lat, double lon) throws SQLException {
        double statePlaneX = CoordinateConverter.lngToStatePlaneX(lon);
        double statePlaneY = CoordinateConverter.latToStatePlaneY(lat);
        double searchRadius = 5000.0;

        String sql =
            "SELECT r.unitid, r.risk_score, r.risk_label " +
            "FROM street_segment_risk r " +
            "JOIN street_segments s ON r.unitid = s.unitid " +
            "WHERE s.gis_mid_x BETWEEN ? - ? AND ? + ? " +
            "  AND s.gis_mid_y BETWEEN ? - ? AND ? + ? " +
            "ORDER BY (POW(s.gis_mid_x - ?, 2) + POW(s.gis_mid_y - ?, 2)) " +
            "LIMIT 1";

        try (Connection c = connection();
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
                    risk.setRiskScore(rs.wasNull() ? null : score);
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

        try (Connection c = connection();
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

    public List<StreetSegmentRisk> findWithinBounds(double west, double south, double east, double north)
        throws SQLException {
        // Bounds are WGS84; convert corners to State Plane for the GIS midpoint filter.
        double x1 = CoordinateConverter.lngToStatePlaneX(west);
        double x2 = CoordinateConverter.lngToStatePlaneX(east);
        double y1 = CoordinateConverter.latToStatePlaneY(south);
        double y2 = CoordinateConverter.latToStatePlaneY(north);
        double minX = Math.min(x1, x2);
        double maxX = Math.max(x1, x2);
        double minY = Math.min(y1, y2);
        double maxY = Math.max(y1, y2);

        String sql =
            "SELECT r.unitid, r.risk_score, r.risk_label, r.cluster_id, r.incident_density, " +
            "       r.night_fraction, r.last_90d_incidents, r.model_version, r.override_reason, " +
            "       s.onstreet, s.gis_mid_y, s.gis_mid_x " +
            "FROM street_segment_risk r " +
            "JOIN street_segments s ON r.unitid = s.unitid " +
            "WHERE s.gis_mid_x BETWEEN ? AND ? " +
            "  AND s.gis_mid_y BETWEEN ? AND ?";

        List<StreetSegmentRisk> list = new ArrayList<>();
        try (Connection c = connection();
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
        risk.setRiskScore(rs.wasNull() ? null : score);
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

        // Convert State Plane midpoints back to WGS84 for map display
        double spY = rs.getDouble("gis_mid_y");
        if (!rs.wasNull()) {
            risk.setLatitude(CoordinateConverter.statePlaneYToLat(spY));
        }
        double spX = rs.getDouble("gis_mid_x");
        if (!rs.wasNull()) {
            risk.setLongitude(CoordinateConverter.statePlaneXToLng(spX));
        }

        return risk;
    }
}
