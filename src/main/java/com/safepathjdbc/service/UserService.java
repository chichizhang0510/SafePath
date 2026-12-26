package com.safepathjdbc.service;

import com.safepathjdbc.dao.AppUserDao;
import com.safepathjdbc.dto.AppUserDto;
import com.safepathjdbc.dto.CreateUserRequest;
import com.safepathjdbc.model.AppUser;
import com.safepathjdbc.security.PasswordHasher;

import java.sql.SQLException;
import java.util.regex.Pattern;

/**
 * User use-cases. Hashes passwords before persistence.
 */
public class UserService {

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final AppUserDao dao;

    public UserService() {
        this(new AppUserDao());
    }

    public UserService(AppUserDao dao) {
        this.dao = dao;
    }

    public AppUserDto create(CreateUserRequest request) throws SQLException {
        if (request == null || request.getEmail() == null || request.getEmail().isBlank()) {
            throw new IllegalArgumentException("email is required");
        }
        String email = request.getEmail().trim().toLowerCase();
        if (!EMAIL.matcher(email).matches()) {
            throw new IllegalArgumentException("email format is invalid");
        }
        if (request.getPassword() == null || request.getPassword().length() < 8) {
            throw new IllegalArgumentException("password must be at least 8 characters");
        }

        AppUser u = new AppUser();
        u.setEmail(email);
        u.setPasswordHash(PasswordHasher.hash(request.getPassword()));
        AppUser saved = dao.create(u);
        return toDto(saved);
    }

    public AppUserDto getById(long id) throws SQLException {
        AppUser u = dao.findById(id);
        return u == null ? null : toDto(u);
    }

    public AppUser createFromForm(String email, String password) throws SQLException {
        CreateUserRequest req = new CreateUserRequest();
        req.setEmail(email);
        req.setPassword(password);
        AppUserDto dto = create(req);
        AppUser u = new AppUser();
        u.setUserId(dto.getUserId());
        u.setEmail(dto.getEmail());
        u.setCreatedAt(dto.getCreatedAt());
        return u;
    }

    public void updatePasswordIfPresent(AppUser existing, String email, String password) throws SQLException {
        if (email != null && !email.isBlank()) {
            existing.setEmail(email.trim().toLowerCase());
        }
        if (password != null && !password.isBlank()) {
            if (password.length() < 8) {
                throw new IllegalArgumentException("password must be at least 8 characters");
            }
            existing.setPasswordHash(PasswordHasher.hash(password));
        }
        dao.update(existing);
    }

    private static AppUserDto toDto(AppUser u) {
        AppUserDto d = new AppUserDto();
        d.setUserId(u.getUserId());
        d.setEmail(u.getEmail());
        d.setCreatedAt(u.getCreatedAt());
        return d;
    }
}
