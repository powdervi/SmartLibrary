package com.smartlibrary.app.model;

import androidx.annotation.Nullable;

/**
 * Hồ sơ đọc TRỰC TIẾP từ chip bằng GET_INFO, chỉ có sau VERIFY_PIN thành công
 * (Master Spec §3.2; Phụ lục A §3.2 Profile 100B; REST M2 draft §4 {@code CardProfileResponse}).
 * <p>Ngày dạng ISO {@code yyyy-MM-dd}; {@code birthDate} null khi chip lưu {@code 00000000}.
 * {@link #toString()} không in dữ liệu bảo vệ.</p>
 */
public final class ProtectedProfile {
    public final String cardUid;
    public final String studentCode;
    public final String fullName;
    @Nullable public final String birthDate;
    @Nullable public final String classDepartment;
    @Nullable public final String expiryDate;
    @Nullable public final String readAt;

    public ProtectedProfile(String cardUid, String studentCode, String fullName, @Nullable String birthDate,
                            @Nullable String classDepartment, @Nullable String expiryDate, @Nullable String readAt) {
        this.cardUid = cardUid;
        this.studentCode = studentCode;
        this.fullName = fullName;
        this.birthDate = birthDate;
        this.classDepartment = classDepartment;
        this.expiryDate = expiryDate;
        this.readAt = readAt;
    }

    @Override
    public String toString() { return "ProtectedProfile[REDACTED]"; }
}
