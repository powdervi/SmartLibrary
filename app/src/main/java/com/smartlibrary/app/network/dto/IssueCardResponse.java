package com.smartlibrary.app.network.dto;

/**
 * Backend 6ca55a2 {@code card/issue/IssueCardResponse} — REST M2 v1.0 APPROVED §1.3; cũng là response của
 * reconcile (§2). Không có {@code puk}/{@code pukDelivery}/{@code truncatedFields} (đã bỏ so với DRAFT, C-2).
 */
public class IssueCardResponse {
    public Long operationId;
    public String operationStatus;
    public Long cardId;
    public String cardUid;
    public Long studentId;
    public String issuanceStatus;
    public String managementStatus;
    public String expiresOn;
    public String issuedAt;
    public boolean replayed;
    public Chip chip;

    public static class Chip {
        public String appletState;
        public Integer pinTriesLeft;
        public Integer pukTriesLeft;
        public String readAt;
    }
}
