package com.smartlibrary.app.network.dto;

public class LoginRequest {
    public final String loginId;
    public final String password;
    public final String role;

    public LoginRequest(String loginId, String password, String role) {
        this.loginId = loginId; this.password = password; this.role = role;
    }
}
