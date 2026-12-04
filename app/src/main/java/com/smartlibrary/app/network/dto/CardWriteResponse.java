package com.smartlibrary.app.network.dto;

/**
 * Phản hồi 200 của các lệnh ghi chip M3 (UNBLOCK / SET_INFO / SET_PHOTO). Backend chưa công bố
 * {@code REST_API_CONTRACT_M3.md} → đọc LỎNG: mọi trường đều tuỳ chọn; HTTP 2xx + {@code data} khác null là thành công.
 * Trường hồ sơ ({@code fullName…}) có khi Backend trả hồ sơ sau SET_INFO. Không chứa PIN/PUK.
 */
public class CardWriteResponse {
    public String cardUid;
    public Long cardId;
    public String appletState;
    public Integer pinTriesLeft;
    public Integer pukTriesLeft;
    public Boolean pinVerified;
    // SET_PHOTO
    public Integer photoBytes;
    public Integer blocks;
    // SET_INFO (nếu Backend trả hồ sơ)
    public String studentCode;
    public String fullName;
    public String birthDate;
    public String classDepartment;
    public String expiryDate;
    // thời điểm
    public String unblockedAt;
    public String updatedAt;
    public String writtenAt;

    @Override
    public String toString() { return "CardWriteResponse[REDACTED]"; }
}
