package com.smartlibrary.app.model;

import androidx.annotation.Nullable;

/** Kết quả CHANGE_PIN thành công (200). Không chứa PIN. */
public final class PinChange {
    public final String cardUid;
    @Nullable public final Long cardId;
    /** null nếu Backend không đọc lại được trạng thái sau khi đổi (PIN vẫn đã đổi). */
    @Nullable public final String appletState;
    /** -1 nếu không có. */
    public final int pinTriesLeft;
    /** true: phiên đã xác thực bằng PIN mới → GET_INFO dùng được ngay trong cùng phiên. */
    public final boolean pinVerified;
    @Nullable public final String changedAt;

    public PinChange(String cardUid, @Nullable Long cardId, @Nullable String appletState, int pinTriesLeft,
                     boolean pinVerified, @Nullable String changedAt) {
        this.cardUid = cardUid;
        this.cardId = cardId;
        this.appletState = appletState;
        this.pinTriesLeft = pinTriesLeft;
        this.pinVerified = pinVerified;
        this.changedAt = changedAt;
    }
}
