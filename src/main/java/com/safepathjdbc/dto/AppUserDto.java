package com.safepathjdbc.dto;

import java.time.LocalDateTime;

/**
 * DTO for AppUser, aligned with Spring's AppUserDto.
 */
public class AppUserDto {

    private Integer userId;
    private String email;
    private LocalDateTime createdAt;

    public Integer getUserId() {
        return userId;
    }

    public void setUserId(Integer userId) {
        this.userId = userId;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}


