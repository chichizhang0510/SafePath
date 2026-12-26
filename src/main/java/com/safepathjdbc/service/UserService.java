package com.safepathjdbc.service;

import com.safepathjdbc.dao.AppUserDao;
import com.safepathjdbc.dto.AppUserDto;
import com.safepathjdbc.model.AppUser;
import com.safepathjdbc.security.PasswordHasher;
import com.safepathjdbc.web.InputValidators;

import java.sql.SQLException;

/**
 * User application service: validation + BCrypt hashing at the boundary.
 */
public class UserService {

    private final AppUserDao dao;

    public UserService(AppUserDao dao) {
        this.dao = dao;
    }

    public AppUserDto create(String email, String plaintextPassword) throws SQLException {
        if (!InputValidators.isValidEmail(email)) {
            throw new IllegalArgumentException("Valid email is required");
        }
        if (plaintextPassword == null || plaintextPassword.length() < 8) {
            throw new IllegalArgumentException("Password must be at least 8 characters");
        }
        if (dao.findByEmail(email.trim()) != null) {
            throw new IllegalArgumentException("Email already registered");
        }

        AppUser u = new AppUser();
        u.setEmail(email.trim().toLowerCase());
        u.setPasswordHash(PasswordHasher.hash(plaintextPassword));
        AppUser saved = dao.create(u);
        return toDto(saved);
    }

    public AppUserDto getById(long id) throws SQLException {
        AppUser u = dao.findById(id);
        return u == null ? null : toDto(u);
    }

    public boolean verifyLogin(String email, String plaintextPassword) throws SQLException {
        if (!InputValidators.isValidEmail(email) || plaintextPassword == null) {
            return false;
        }
        AppUser u = dao.findByEmail(email.trim());
        if (u == null) {
            return false;
        }
        return PasswordHasher.matches(plaintextPassword, u.getPasswordHash());
    }

    public static AppUserDto toDto(AppUser u) {
        if (u == null) return null;
        AppUserDto d = new AppUserDto();
        d.setUserId(u.getUserId());
        d.setEmail(u.getEmail());
        d.setCreatedAt(u.getCreatedAt());
        return d;
    }
}
