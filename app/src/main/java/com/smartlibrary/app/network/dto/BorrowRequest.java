package com.smartlibrary.app.network.dto;

public class BorrowRequest {
    public final String cardId;
    public final String copyId;
    public final String pinToken;

    public BorrowRequest(String cardId, String copyId, String pinToken) {
        this.cardId = cardId; this.copyId = copyId; this.pinToken = pinToken;
    }
}
