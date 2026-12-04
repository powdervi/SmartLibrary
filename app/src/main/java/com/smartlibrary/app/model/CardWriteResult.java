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
    /** Hồ sơ Backend trả kèm sau SET_INFO (nếu có). */
    @Nullable public final ProtectedProfile profile;
    @Nullable public final String at;

    public CardWriteResult(@Nullable String cardUid, @Nullable Long cardId, @Nullable String appletState, int pinTriesLeft,
                           int pukTriesLeft, boolean pinVerified, int photoBytes, @Nullable ProtectedProfile profile,
                           @Nullable String at) {
        this.cardUid = cardUid;
        this.cardId = cardId;
        this.appletState = appletState;
        this.pinTriesLeft = pinTriesLeft;
        this.pukTriesLeft = pukTriesLeft;
        this.pinVerified = pinVerified;
        this.photoBytes = photoBytes;
        this.profile = profile;
        this.at = at;
    }

    @Override
    public String toString() { return "CardWriteResult[REDACTED]"; }
}
