package com.smartlibrary.app.network.dto;

/**
 * {@code POST /card-sessions/{id}/change-pin} → data (Backend {@code ChangePinResponse}, M3-PIN-B1). Không có PIN.
 * {@code appletState}/{@code pinTriesLeft} null nếu bước đọc lại GET_STATUS sau CHANGE_PIN lỗi (PIN VẪN đã đổi).
 */
public class ChangePinResponse {
    public boolean changed;
    public String cardUid;
    public Long cardId;
    public String appletState;
    public Integer pinTriesLeft;
    public boolean pinVerified;
    public String changedAt;
}
