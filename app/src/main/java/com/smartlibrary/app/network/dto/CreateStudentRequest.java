package com.smartlibrary.app.network.dto;

/**
 * POST /api/v1/students. Ràng buộc Backend: studentCode 4–12 chữ/số (bắt buộc),
 * fullName ≤150 (bắt buộc), dateOfBirth trong quá khứ, classDepartment ≤120, avatarUrl là URL ≤512.
 * Trường null không được gửi (Gson bỏ null).
 */
public class CreateStudentRequest {
    public String studentCode;
    public String fullName;
    public String dateOfBirth;
    public String classDepartment;
    public String avatarUrl;
}
