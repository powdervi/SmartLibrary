package com.smartlibrary.app.network.dto;

/**
 * Hồ sơ sinh viên — khớp {@code StudentResponse} của Backend.
 * dateOfBirth dạng ISO yyyy-MM-dd; createdAt/updatedAt dạng ISO-8601 Instant (UTC).
 */
public class StudentResponse {
    public Long id;
    public String studentCode;
    public String fullName;
    public String dateOfBirth;
    public String classDepartment;
    public String avatarUrl;
    public Long userId;
    public String createdAt;
    public String updatedAt;
}
