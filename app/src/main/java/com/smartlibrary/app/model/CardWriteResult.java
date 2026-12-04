package com.smartlibrary.app.model;

import androidx.annotation.Nullable;

/** Kết quả một lệnh ghi chip M3 thành công (UNBLOCK / SET_INFO / SET_PHOTO). Không chứa PIN/PUK. -1 = Backend không trả. */
public final class CardWriteResult {
    @Nullable public final String cardUid;
    @Nullable public final Long cardId;
    @Nullable public final String appletState;
    public final int pinTriesLeft;
    public final int pukTriesLeft;
    public final boolean pinVerified;
    public final int photoBytes;
    /** Hồ sơ sau SET_INFO ({@code data.profile}); null nếu không có. */
    @Nullable public final ProtectedProfile profile;
    @Nullable public final String at;
    /** SET_INFO/SET_PHOTO: Backend đã đọc lại từ chip và khớp ({@code verified}); null nếu không có trường. */
    @Nullable public final Boolean verified;
    /** SET_INFO: MySQL {@code students} đã đồng bộ; null nếu không có trường. */
    @Nullable public final Boolean mysqlSynced;
    @Nullable public final Long operationId;

    public CardWriteResult(@Nullable String cardUid, @Nullable Long cardId, @Nullable String appletState, int pinTriesLeft,
                           int pukTriesLeft, boolean pinVerified, int photoBytes, @Nullable ProtectedProfile profile,
                           @Nullable String at) {
        this(cardUid, cardId, appletState, pinTriesLeft, pukTriesLeft, pinVerified, photoBytes, profile, at, null, null, null);
    }

    public CardWriteResult(@Nullable String cardUid, @Nullable Long cardId, @Nullable String appletState, int pinTriesLeft,
                           int pukTriesLeft, boolean pinVerified, int photoBytes, @Nullable ProtectedProfile profile,
                           @Nullable String at, @Nullable Boolean verified, @Nullable Boolean mysqlSynced,
                           @Nullable Long operationId) {
        this.cardUid = cardUid;
        this.cardId = cardId;
        this.appletState = appletState;
        this.pinTriesLeft = pinTriesLeft;
        this.pukTriesLeft = pukTriesLeft;
        this.pinVerified = pinVerified;
        this.photoBytes = photoBytes;
        this.profile = profile;
        this.at = at;
        this.verified = verified;
        this.mysqlSynced = mysqlSynced;
        this.operationId = operationId;
    }

    @Override
    public String toString() { return "CardWriteResult[REDACTED]"; }
}
