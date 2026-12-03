package com.smartlibrary.app.network.dto;

/**
 * GET /api/v1/auth/me → data. Khớp {@code CurrentAccountResponse} của Backend.
 * role ∈ {ADMIN, STUDENT}; status ∈ {ACTIVE, LOCKED, DISABLED}; studentId null với ADMIN.
 */
public class AccountResponse {
    public Long id;
    public String username;
    public String role;
    public String status;
    public Long studentId;
}
