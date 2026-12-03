package com.smartlibrary.app.network.dto;

/**
 * PATCH /api/v1/students/{id}. Trường null = giữ nguyên (Gson không gửi null).
 * Không có studentCode: Backend không cho sửa MSSV.
 */
public class UpdateStudentRequest {
    public String fullName;
    public String dateOfBirth;
    public String classDepartment;
    public String avatarUrl;

    public boolean isEmpty() {
        return fullName == null && dateOfBirth == null && classDepartment == null && avatarUrl == null;
    }
}
