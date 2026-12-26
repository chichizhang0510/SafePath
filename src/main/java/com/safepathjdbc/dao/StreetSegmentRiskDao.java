package com.safepathjdbc.dao;

import com.safepathjdbc.model.StreetSegmentRisk;
import com.safepathjdbc.util.ConnectionManager;
import com.safepathjdbc.util.CoordinateConverter;
import com.safepathjdbc.util.SpatialSegmentIndex;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

/**
 * JDBC access for street_segment_risk joined to street_segments.
 * Nearest-segment lookup uses an in-memory spatial grid instead of a
 * per-point bounding-box filesort.
 */
public class StreetSegmentRiskDao {

    private static final String FULL_SELECT =
        "SELECT r.unitid, r.risk_score, r.risk_label, r.cluster_id, r.incident_density, " +
        "       r.night_fraction, r.last_90d_incidents, r.model_version, r.override_reason, r.updated_at, " +
        "       s.onstreet, s.gis_mid_y, s.gis_mid_x " +
        "FROM street_segment_risk r " +
        "JOIN street_segments s ON r.unitid = s.unitid ";

    public StreetSegmentRisk findNearestSegment(double lat, double lon) throws SQLException {
        SpatialSegmentIndex.ensureLoaded(this);
        return SpatialSegmentIndex.findNearest(lat, lon);
    }

    public StreetSegmentRisk findByUnitidWithStreet(String unitid) throws SQLException {
        String sql = FULL_SELECT + "WHERE r.unitid = ?";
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

    public List<StreetSegmentRisk> findWithinBounds(double west, double south, double east, double north) throws SQLException {
        boolean wgs84 = CoordinateConverter.looksLikeWgs84(west, south)
            && CoordinateConverter.looksLikeWgs84(east, north);

        double minX;
        double maxX;
        double minY;
        double maxY;
        if (wgs84) {
            double[] sw = CoordinateConverter.wgs84ToStatePlane(south, west);
            double[] ne = CoordinateConverter.wgs84ToStatePlane(north, east);
            minX = Math.min(sw[0], ne[0]);
            maxX = Math.max(sw[0], ne[0]);
            minY = Math.min(sw[1], ne[1]);
            maxY = Math.max(sw[1], ne[1]);
        } else {
            minX = west;
            maxX = east;
            minY = south;
            maxY = north;
        }

        String sql = FULL_SELECT +
            "WHERE s.gis_mid_x BETWEEN ? AND ? " +
            "  AND s.gis_mid_y BETWEEN ? AND ? " +
            "LIMIT 2000";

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

    public List<StreetSegmentRisk> findAllWithStreet() throws SQLException {
        String sql = FULL_SELECT + "WHERE s.gis_mid_x IS NOT NULL AND s.gis_mid_y IS NOT NULL";
        List<StreetSegmentRisk> list = new ArrayList<>();
        try (Connection c = ConnectionManager.getConnection();
             PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(mapFull(rs));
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

        Timestamp updated = rs.getTimestamp("updated_at");
        if (updated != null) {
            risk.setUpdatedAt(updated.toLocalDateTime());
        }

        double rawY = rs.getDouble("gis_mid_y");
        boolean yNull = rs.wasNull();
        double rawX = rs.getDouble("gis_mid_x");
        boolean xNull = rs.wasNull();
        if (!xNull && !yNull) {
            if (CoordinateConverter.looksLikeWgs84(rawX, rawY)) {
                risk.setLongitude(rawX);
                risk.setLatitude(rawY);
                double[] plane = CoordinateConverter.wgs84ToStatePlane(rawY, rawX);
                risk.setStatePlaneX(plane[0]);
                risk.setStatePlaneY(plane[1]);
            } else {
                risk.setStatePlaneX(rawX);
                risk.setStatePlaneY(rawY);
                double[] wgs = CoordinateConverter.statePlaneToWgs84(rawX, rawY);
                risk.setLatitude(wgs[0]);
                risk.setLongitude(wgs[1]);
            }
        }
        return risk;
    }
}
