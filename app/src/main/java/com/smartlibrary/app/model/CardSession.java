package com.smartlibrary.app.model;

import androidx.annotation.Nullable;

/** Phiên làm việc với thẻ trên Backend (CardSessionResponse). Chỉ ADMIN đã mở mới dùng được sessionId. */
public final class CardSession {
    public final String sessionId;
    public final String readerName;
    public final String connectionStatus;
    /** ISO-8601 UTC: Backend tự đóng phiên nếu không dùng tới thời điểm này (idle 2 phút). */
    @Nullable public final String idleExpiresAt;
    public final ChipStatus status;

    public CardSession(String sessionId, String readerName, String connectionStatus,
                       @Nullable String idleExpiresAt, ChipStatus status) {
        this.sessionId = sessionId;
        this.readerName = readerName;
        this.connectionStatus = connectionStatus;
        this.idleExpiresAt = idleExpiresAt;
        this.status = status;
    }

    /** Sau GET status: trạng thái chip mới; hạn idle không còn đúng (Backend không trả lại) nên bỏ. */
    public CardSession withStatus(ChipStatus s) {
        return new CardSession(sessionId, readerName, connectionStatus, null, s);
    }
}
