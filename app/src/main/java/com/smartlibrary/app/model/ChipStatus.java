package com.smartlibrary.app.model;

import androidx.annotation.Nullable;

/**
 * Kết quả GET_STATUS do Backend vừa đọc từ chip (ChipStatusResponse) — KHÔNG phải dữ liệu bảo vệ.
 * {@code cardId}/{@code studentId} do Backend tra MySQL theo CardID; null với thẻ BLANK/chưa đăng ký.
 */
public final class ChipStatus {
    public static final String BLANK = "BLANK";
    public static final String ACTIVE = "ACTIVE";
    public static final String PIN_BLOCKED = "PIN_BLOCKED";
    public static final String DESTROYED = "DESTROYED";

    public final String cardUid;
    /** BLANK | ACTIVE | PIN_BLOCKED | DESTROYED (giữ nguyên chuỗi Backend; giá trị lạ vẫn hiển thị). */
    public final String appletState;
    public final int pinTriesLeft;
    public final int pukTriesLeft;
    /** ISO-8601 UTC. */
    @Nullable public final String readAt;
    @Nullable public final Long cardId;
    @Nullable public final Long studentId;

    public ChipStatus(String cardUid, String appletState, int pinTriesLeft, int pukTriesLeft,
                      @Nullable String readAt, @Nullable Long cardId, @Nullable Long studentId) {
        this.cardUid = cardUid;
        this.appletState = appletState;
        this.pinTriesLeft = pinTriesLeft;
        this.pukTriesLeft = pukTriesLeft;
        this.readAt = readAt;
        this.cardId = cardId;
        this.studentId = studentId;
    }

    public boolean isBlank() { return BLANK.equals(appletState); }

    public boolean isRegistered() { return cardId != null; }
}
