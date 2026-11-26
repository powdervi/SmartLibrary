package com.smartlibrary.app.model;

/** Vòng đời thẻ thông minh. */
public enum CardStatus {
    UNISSUED("Thẻ trắng"),
    ACTIVE("Hoạt động"),
    PIN_BLOCKED("Khóa PIN"),
    EXPIRED("Hết hạn"),
    REVOKED("Đã thu hồi"),
    CANCELLED("Đã hủy");

    public final String label;

    CardStatus(String label) { this.label = label; }
}
