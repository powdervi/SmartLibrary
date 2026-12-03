package com.smartlibrary.app.model;

/**
 * Hồ sơ đọc TRỰC TIẾP từ chip bằng GET_INFO, chỉ có sau VERIFY_PIN thành công
 * (Master Spec §3.2, Phụ lục A §3.2 — Profile 100B: studentId 12 + fullName 48 + birthDate 4 BCD
 * + classDepartment 32 + expiryDate 4 BCD).
 * <p>Ngày giữ dạng chuỗi ISO {@code yyyy-MM-dd} như Backend trả về. DTO REST chưa chốt (chờ
 * {@code REST_API_CONTRACT_M2_DRAFT.md}); lớp này là model miền phía Android.
 * {@link #toString()} không in dữ liệu bảo vệ.</p>
 */
public final class ProtectedProfile {
    public final String studentCode;
    public final String fullName;
    public final String birthDate;
    public final String classDepartment;
    public final String expiryDate;

    public ProtectedProfile(String studentCode, String fullName, String birthDate, String classDepartment, String expiryDate) {
        this.studentCode = studentCode;
        this.fullName = fullName;
        this.birthDate = birthDate;
        this.classDepartment = classDepartment;
        this.expiryDate = expiryDate;
    }

    @Override
    public String toString() { return "ProtectedProfile[REDACTED]"; }
}
