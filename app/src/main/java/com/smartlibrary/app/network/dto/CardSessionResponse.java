package com.smartlibrary.app.network.dto;

/** Backend: cardgateway/dto/CardSessionResponse. */
public class CardSessionResponse {
    public String sessionId;
    public String readerName;
    public String connectionStatus;
    public String idleExpiresAt;
    public ChipStatusResponse status;
}
