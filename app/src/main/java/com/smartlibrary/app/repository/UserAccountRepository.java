package com.smartlibrary.app.repository;

import com.smartlibrary.app.model.StudentAccount;

/** Quản lý tài khoản đăng nhập (ADMIN). Remote: {@code POST /api/v1/users}. */
public interface UserAccountRepository {
    /**
     * Cấp tài khoản STUDENT gắn với hồ sơ {@code studentId}. Role luôn là STUDENT (không tạo ADMIN được).
     * {@code password} bị ghi đè ('\0') ngay sau khi dựng request, kể cả khi lỗi.
     */
    void createStudentAccount(long studentId, String username, char[] password, RepoCallback<StudentAccount> cb);
}
