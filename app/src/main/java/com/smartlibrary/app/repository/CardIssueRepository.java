package com.smartlibrary.app.repository;

import com.smartlibrary.app.model.IssuedCard;

/**
 * Phát hành thẻ — REST M2 v1.0 APPROVED (Backend 6ca55a2): {@code POST /api/v1/cards/issue} (§1) và
 * {@code POST /api/v1/cards/operations/{operationId}/reconcile} (§2). Bản Remote: {@code RemoteCardIssueRepository}.
 * <ul>
 *   <li>Mỗi lời gọi {@link #issue} gửi ĐÚNG một HTTP request (không retry ngầm). Bản cài đặt sao chép PIN/PUK vào
 *   body rồi xoá body khi xong; KHÔNG xoá mảng của người gọi (người gọi giữ để retry cùng body).</li>
 *   <li>Lỗi: {@code Result.code} = {@code error.code}; {@code details.operationId/cardId/observedState/sw} trong
 *   {@code Result.details}.</li>
 * </ul>
 */
public interface CardIssueRepository {
    void issue(String idempotencyKey, String sessionId, long studentId, char[] pin, char[] puk, String expiresOn,
               RepoCallback<IssuedCard> cb);

    void reconcile(long operationId, String sessionId, RepoCallback<IssuedCard> cb);
}
