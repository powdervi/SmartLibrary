package com.smartlibrary.app.model;

/** Loại giao dịch. writesCard = giao dịch ghi lên chip và tăng bộ đếm. */
public enum TxType {
    BORROW("Mượn sách", true),
    RETURN("Trả sách", true),
    TOP_UP("Nạp tiền", true),
    PAY_FINE("Thanh toán phạt", true),
    ISSUE("Phát hành thẻ", false),
    CHANGE_PIN("Đổi PIN", true),
    UNBLOCK("Mở khóa PIN", true),
    RENEW("Gia hạn thẻ", true),
    REVOKE("Thu hồi thẻ", false),
    PROFILE("Cập nhật hồ sơ thẻ", true),
    PHOTO("Cập nhật ảnh thẻ", true);

    public final String label;
    public final boolean writesCard;

    TxType(String label, boolean writesCard) { this.label = label; this.writesCard = writesCard; }
}
