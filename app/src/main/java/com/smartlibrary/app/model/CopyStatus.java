package com.smartlibrary.app.model;

public enum CopyStatus {
    AVAILABLE("Sẵn sàng"),
    BORROWED("Đang mượn"),
    DAMAGED("Hư hỏng"),
    LOST("Thất lạc");

    public final String label;

    CopyStatus(String label) { this.label = label; }
}
