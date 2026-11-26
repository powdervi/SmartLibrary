package com.smartlibrary.app.network.dto;

public class MoneyRequest {
    public final String cardId;
    public final long amount;
    public final String pinToken;

    public MoneyRequest(String cardId, long amount, String pinToken) {
        this.cardId = cardId; this.amount = amount; this.pinToken = pinToken;
    }
}
