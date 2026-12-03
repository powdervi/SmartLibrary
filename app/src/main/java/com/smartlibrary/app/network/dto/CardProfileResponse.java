package com.smartlibrary.app.network.dto;

/**
 * Backend (9c5f591): {@code cardgateway/dto/CardProfileResponse(String cardUid, String studentCode,
 * String fullName, LocalDate birthDate, String classDepartment, LocalDate expiryDate, String source,
 * Instant readAt)} — M2 draft §4. Ngày dạng {@code yyyy-MM-dd}; {@code birthDate} có thể null (chip lưu 00000000).
 * Dữ liệu bảo vệ: {@link #toString()} không in giá trị.
 */
public class CardProfileResponse {
    public String cardUid;
    public String studentCode;
    public String fullName;
    public String birthDate;
    public String classDepartment;
    public String expiryDate;
    public String source;
    public String readAt;

    @Override
    public String toString() { return "CardProfileResponse[REDACTED]"; }
}
