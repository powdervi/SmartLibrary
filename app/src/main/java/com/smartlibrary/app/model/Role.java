package com.smartlibrary.app.model;

import androidx.annotation.Nullable;

/**
 * Vai trò trong ứng dụng: ADMIN = Thủ thư, USER = Sinh viên.
 * Backend dùng ADMIN | STUDENT — ánh xạ duy nhất qua {@link #fromBackend(String)}.
 */
public enum Role {
    ADMIN, USER;

    /** "ADMIN" → ADMIN, "STUDENT" → USER; giá trị khác → null (từ chối đăng nhập). */
    @Nullable
    public static Role fromBackend(@Nullable String backendRole) {
        if ("ADMIN".equals(backendRole)) return ADMIN;
        if ("STUDENT".equals(backendRole)) return USER;
        return null;
    }
}
