package com.smartlibrary.app.network.dto;

/**
 * Backend 6ca55a2 {@code ReconcileIssueRequest(@NotBlank @Size(max=64) String sessionId)} — REST M2 v1.0 §2.
 * Chỉ {@code sessionId}; KHÔNG có {@code sameCardConfirmed} (đã bỏ, M2-D10 / C-7).
 */
public class ReconcileIssueRequest {
    public final String sessionId;

    public ReconcileIssueRequest(String sessionId) { this.sessionId = sessionId; }
}
