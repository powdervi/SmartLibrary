package com.smartlibrary.app.model;

public enum TxStatus {
    SUCCESS("Thành công"),
    FAILED("Thất bại"),
    PENDING("Chờ đối soát");

    public final String label;

    TxStatus(String label) { this.label = label; }
}
