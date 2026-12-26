package com.safepathjdbc.dao;

import com.safepathjdbc.model.AppUser;
import com.safepathjdbc.util.ConnectionManager;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

public class AppUserDao {

    private final DataSource dataSource;

    public AppUserDao() {
        this(null);
    }

    public AppUserDao(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    private Connection connection() throws SQLException {
        return dataSource != null ? dataSource.getConnection() : ConnectionManager.getConnection();
    }

    public AppUser create(AppUser u) throws SQLException {
        String sql = "INSERT INTO users (email, password_hash) VALUES (?, ?)";
        try (Connection c = connection();
             PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, u.getEmail());
            ps.setString(2, u.getPasswordHash());
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    u.setUserId(rs.getInt(1));
                }
            }
            return u;
        }
    }

    public AppUser findById(Long id) throws SQLException {
        String sql = "SELECT user_id, email, password_hash, created_at FROM users WHERE user_id = ?";
        try (Connection c = connection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return map(rs);
                }
                return null;
            }
        }
    }

    public AppUser findByEmail(String email) throws SQLException {
        String sql = "SELECT user_id, email, password_hash, created_at FROM users WHERE LOWER(email) = LOWER(?)";
        try (Connection c = connection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, email);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return map(rs);
                }
                return null;
            }
        }
    }

    public List<AppUser> findAll() throws SQLException {
        String sql = "SELECT user_id, email, password_hash, created_at FROM users ORDER BY user_id";
        List<AppUser> list = new ArrayList<>();
        try (Connection c = connection();
             PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(map(rs));
            }
        }
        return list;
    }

    public boolean update(AppUser u) throws SQLException {
        String sql = "UPDATE users SET email = ?, password_hash = ? WHERE user_id = ?";
        try (Connection c = connection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, u.getEmail());
            ps.setString(2, u.getPasswordHash());
            ps.setInt(3, u.getUserId());
            return ps.executeUpdate() > 0;
        }
    }

    public boolean delete(Long id) throws SQLException {
        String sql = "DELETE FROM users WHERE user_id = ?";
        try (Connection c = connection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    public List<AppUser> searchByEmail(String emailPattern) throws SQLException {
        if (emailPattern == null || emailPattern.trim().isEmpty()) {
            return findAll();
        }
        String sql = "SELECT user_id, email, password_hash, created_at FROM users WHERE LOWER(email) LIKE LOWER(?) ORDER BY user_id";
        List<AppUser> list = new ArrayList<>();
        try (Connection c = connection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, "%" + emailPattern.trim() + "%");
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(map(rs));
                }
            }
        }
        return list;
    }

    private static AppUser map(ResultSet rs) throws SQLException {
        Timestamp ts = rs.getTimestamp("created_at");
        return new AppUser(
            rs.getInt("user_id"),
            rs.getString("email"),
            rs.getString("password_hash"),
            ts == null ? null : ts.toLocalDateTime()
        );
    }
}
