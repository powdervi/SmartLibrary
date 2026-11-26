package com.smartlibrary.app.network.dto;

public class CopyRequest {
    public final String copyId;
    public final String shelf;
    public final String status;

    public CopyRequest(String copyId, String shelf, String status) {
        this.copyId = copyId; this.shelf = shelf; this.status = status;
    }
}
