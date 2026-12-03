package com.smartlibrary.app.network.dto;

/**
 * Backend (9c5f591): {@code cardgateway/dto/VerifyPinResponse(boolean verified, String cardUid,
 * ChipState appletState, int pinTriesLeft, Instant verifiedAt)} — M2 draft §3.
 */
public class VerifyPinResponse {
    public boolean verified;
    public String cardUid;
    public String appletState;
    public Integer pinTriesLeft;
    public String verifiedAt;
}
