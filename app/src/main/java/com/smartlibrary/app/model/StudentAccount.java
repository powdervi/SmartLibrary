package com.smartlibrary.app.model;

/** Tài khoản đăng nhập STUDENT vừa cấp (không chứa mật khẩu). */
public final class StudentAccount {
    public final long userId;
    public final String username;
    public final String role;
    public final String status;
    public final Long studentId;

    public StudentAccount(long userId, String username, String role, String status, Long studentId) {
        this.userId = userId;
        this.username = username;
        this.role = role;
        this.status = status;
        this.studentId = studentId;
    }
}
