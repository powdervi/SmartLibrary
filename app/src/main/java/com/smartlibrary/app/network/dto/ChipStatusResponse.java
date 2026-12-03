package com.smartlibrary.app.network.dto;

/** Backend: cardgateway/dto/ChipStatusResponse (Instant → chuỗi ISO-8601). */
public class ChipStatusResponse {
    public String cardUid;
    public String appletState;
    public int pinTriesLeft;
    public int pukTriesLeft;
    public String readAt;
    public Long cardId;
    public Long studentId;
}
