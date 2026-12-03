package com.smartlibrary.app.model;

import androidx.annotation.Nullable;

/**
 * Kết quả phát hành thẻ (ISSUE_CARD) — chỉ tạo khi Backend xác nhận applet trả 9000
 * (Master Spec §6.5: {@code cardId, cardUid, issuanceStatus, managementStatus}).
 * <p>{@link #puk}: PUK hiển thị một lần nếu hệ thống sinh PUK. Nguồn PUK (Admin nhập theo
 * Spec §9.3 hay Backend sinh) CHƯA CHỐT — chờ hợp đồng M2.</p>
 */
public final class IssuedCard {
    public final long cardId;
    public final String cardUid;
    public final String issuanceStatus;
    public final String managementStatus;
    @Nullable public final OneTimeSecret puk;

    public IssuedCard(long cardId, String cardUid, String issuanceStatus, String managementStatus, @Nullable OneTimeSecret puk) {
        this.cardId = cardId;
        this.cardUid = cardUid;
        this.issuanceStatus = issuanceStatus;
        this.managementStatus = managementStatus;
        this.puk = puk;
    }
}
