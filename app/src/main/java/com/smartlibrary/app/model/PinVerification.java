package com.smartlibrary.app.model;

/** Kết quả VERIFY_PIN thành công (M2 draft §3): trạng thái thẻ đọc lại bằng GET_STATUS sau khi xác thực. */
public final class PinVerification {
    public final String cardUid;
    public final String appletState;
    /** -1 nếu Backend không trả. */
    public final int pinTriesLeft;
    public final String verifiedAt;

    public PinVerification(String cardUid, String appletState, int pinTriesLeft, String verifiedAt) {
        this.cardUid = cardUid;
        this.appletState = appletState;
        this.pinTriesLeft = pinTriesLeft;
        this.verifiedAt = verifiedAt;
    }
}
