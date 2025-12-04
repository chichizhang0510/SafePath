package com.safepathjdbc.dto;

/**
 * Request body for creating user, aligned with Spring's CreateUserRequest.
 */
public class CreateUserRequest {

    private String email;
    private String password;

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }
}


