package com.smartlibrary.app.network.dto;

/**
 * {@code POST /api/v1/users} → data. Khớp {@code UserResponse} của Backend.
 * Không có trường mật khẩu/hash.
 */
public class UserResponse {
    public Long id;
    public String username;
    public String role;
    public String status;
    public Long studentId;
    public String lastLoginAt;
    public String createdAt;
}
