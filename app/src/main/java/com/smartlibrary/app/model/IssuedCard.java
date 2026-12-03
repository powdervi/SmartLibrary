package com.smartlibrary.app.model;

import androidx.annotation.Nullable;

/**
 * Kết quả ISSUE_CARD hoặc reconcile — REST M2 v1.0 APPROVED §1.3 {@code IssueCardResponse} (Backend 6ca55a2).
 * <p><b>Không có PIN/PUK</b> (M2-D2/D3): PUK do Android sinh trước khi gửi và đã giao thủ thư lưu.</p>
 */
public final class IssuedCard {
    public final long operationId;
    /** {@code SUCCEEDED} (ISSUE trả 9000) hoặc {@code RECONCILED}. */
    public final String operationStatus;
    public final long cardId;
    public final String cardUid;
    public final long studentId;
    public final String issuanceStatus;
    public final String managementStatus;
    public final String expiresOn;
    @Nullable public final String issuedAt;
    /** true: kết quả lấy từ journal (retry cùng key), không có APDU nào được gửi. */
    public final boolean replayed;
    /** GET_STATUS đọc lại trong cùng unit; null khi replay hoặc không đọc lại được. */
    @Nullable public final ChipStatus chip;

    public IssuedCard(long operationId, String operationStatus, long cardId, String cardUid, long studentId,
                      String issuanceStatus, String managementStatus, String expiresOn, @Nullable String issuedAt,
                      boolean replayed, @Nullable ChipStatus chip) {
        this.operationId = operationId;
        this.operationStatus = operationStatus;
        this.cardId = cardId;
        this.cardUid = cardUid;
        this.studentId = studentId;
        this.issuanceStatus = issuanceStatus;
        this.managementStatus = managementStatus;
        this.expiresOn = expiresOn;
        this.issuedAt = issuedAt;
        this.replayed = replayed;
        this.chip = chip;
    }

    public boolean isReconciled() { return "RECONCILED".equals(operationStatus); }
}
