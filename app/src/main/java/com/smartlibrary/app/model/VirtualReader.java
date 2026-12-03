package com.smartlibrary.app.model;

/** Đầu đọc PC/SC do Backend báo (GET /api/v1/virtual-readers). {@code configured} = đầu đọc Backend mở phiên. */
public final class VirtualReader {
    public final String name;
    public final boolean cardPresent;
    public final boolean configured;

    public VirtualReader(String name, boolean cardPresent, boolean configured) {
        this.name = name;
        this.cardPresent = cardPresent;
        this.configured = configured;
    }
}
