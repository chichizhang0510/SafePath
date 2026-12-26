package com.safepathjdbc.dao;

import com.safepathjdbc.model.TripSession;
import com.safepathjdbc.util.ConnectionManager;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;

public class TripSessionDao {

    public TripSession create(TripSession trip) throws SQLException {
        String sql = "INSERT INTO trip_sessions (trip_id, share_token, user_id, origin_lat, origin_lon, dest_lat, dest_lon, " +
            "last_lat, last_lon, contact_label, expected_arrival_at, status) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection c = ConnectionManager.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, trip.getTripId());
            ps.setString(2, trip.getShareToken());
            if (trip.getUserId() == null) ps.setNull(3, Types.INTEGER); else ps.setInt(3, trip.getUserId());
            ps.setDouble(4, trip.getOriginLat());
            ps.setDouble(5, trip.getOriginLon());
            ps.setDouble(6, trip.getDestLat());
            ps.setDouble(7, trip.getDestLon());
            if (trip.getLastLat() == null) ps.setNull(8, Types.DOUBLE); else ps.setDouble(8, trip.getLastLat());
            if (trip.getLastLon() == null) ps.setNull(9, Types.DOUBLE); else ps.setDouble(9, trip.getLastLon());
            ps.setString(10, trip.getContactLabel());
            ps.setTimestamp(11, Timestamp.valueOf(trip.getExpectedArrivalAt()));
            ps.setString(12, trip.getStatus());
            ps.executeUpdate();
            return trip;
        }
    }

    public TripSession findById(String tripId) throws SQLException {
        return findOne("SELECT * FROM trip_sessions WHERE trip_id = ?", tripId);
    }

    public TripSession findByShareToken(String token) throws SQLException {
        return findOne("SELECT * FROM trip_sessions WHERE share_token = ?", token);
    }

    public boolean updateStatus(String tripId, String status) throws SQLException {
        String sql = "UPDATE trip_sessions SET status = ? WHERE trip_id = ?";
        try (Connection c = ConnectionManager.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, status);
            ps.setString(2, tripId);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean updateLocation(String tripId, double lat, double lon) throws SQLException {
        String sql = "UPDATE trip_sessions SET last_lat = ?, last_lon = ? WHERE trip_id = ? AND status IN ('ACTIVE','OVERDUE')";
        try (Connection c = ConnectionManager.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setDouble(1, lat);
            ps.setDouble(2, lon);
            ps.setString(3, tripId);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean markSos(String tripId, Double lat, Double lon, String note) throws SQLException {
        String sql = "UPDATE trip_sessions SET status = 'SOS', sos_triggered_at = ?, sos_note = ?, " +
            "last_lat = COALESCE(?, last_lat), last_lon = COALESCE(?, last_lon) WHERE trip_id = ?";
        try (Connection c = ConnectionManager.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setTimestamp(1, Timestamp.valueOf(java.time.LocalDateTime.now()));
            ps.setString(2, note);
            if (lat == null) ps.setNull(3, Types.DOUBLE); else ps.setDouble(3, lat);
            if (lon == null) ps.setNull(4, Types.DOUBLE); else ps.setDouble(4, lon);
            ps.setString(5, tripId);
            return ps.executeUpdate() > 0;
        }
    }

    public int markOverdue() throws SQLException {
        String sql = "UPDATE trip_sessions SET status = 'OVERDUE' WHERE status = 'ACTIVE' AND expected_arrival_at < CURRENT_TIMESTAMP";
        try (Connection c = ConnectionManager.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            return ps.executeUpdate();
        }
    }

    private TripSession findOne(String sql, String key) throws SQLException {
        try (Connection c = ConnectionManager.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return map(rs);
                }
            }
        }
        return null;
    }

    private TripSession map(ResultSet rs) throws SQLException {
        TripSession t = new TripSession();
        t.setTripId(rs.getString("trip_id"));
        t.setShareToken(rs.getString("share_token"));
        int userId = rs.getInt("user_id");
        t.setUserId(rs.wasNull() ? null : userId);
        t.setOriginLat(rs.getDouble("origin_lat"));
        t.setOriginLon(rs.getDouble("origin_lon"));
        t.setDestLat(rs.getDouble("dest_lat"));
        t.setDestLon(rs.getDouble("dest_lon"));
        double lastLat = rs.getDouble("last_lat");
        t.setLastLat(rs.wasNull() ? null : lastLat);
        double lastLon = rs.getDouble("last_lon");
        t.setLastLon(rs.wasNull() ? null : lastLon);
        t.setContactLabel(rs.getString("contact_label"));
        Timestamp expected = rs.getTimestamp("expected_arrival_at");
        t.setExpectedArrivalAt(expected == null ? null : expected.toLocalDateTime());
        t.setStatus(rs.getString("status"));
        Timestamp sos = rs.getTimestamp("sos_triggered_at");
        t.setSosTriggeredAt(sos == null ? null : sos.toLocalDateTime());
        t.setSosNote(rs.getString("sos_note"));
        Timestamp created = rs.getTimestamp("created_at");
        t.setCreatedAt(created == null ? null : created.toLocalDateTime());
        Timestamp updated = rs.getTimestamp("updated_at");
        t.setUpdatedAt(updated == null ? null : updated.toLocalDateTime());
        return t;
    }
}
