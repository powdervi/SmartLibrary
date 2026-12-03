package com.smartlibrary.app.network.dto;

/**
 * Backend: cardgateway/dto/OpenCardSessionRequest — cả hai trường tuỳ chọn (Gson bỏ trường null).
 * Android chưa dùng {@code cardId} (MySQL PK) ở M1.
 */
public class OpenCardSessionRequest {
    public final String readerName;
    public final Long cardId;

    public OpenCardSessionRequest(String readerName, Long cardId) {
        this.readerName = readerName;
        this.cardId = cardId;
    }
}
