package com.smartlibrary.app.repository;

import com.smartlibrary.app.model.IssuedCard;
import com.smartlibrary.app.viewmodel.IssueCardDraft;

/**
 * Phát hành thẻ (ISSUE_CARD) qua Backend (Master Spec §5.3 {@code POST /cards/issue}, §6.5, §9.3).
 * <p><b>CHỜ HỢP ĐỒNG M2:</b> chưa có bản Remote. Body/response trong Spec §6.5 là ĐỀ XUẤT
 * (cardUid do ai sinh, PUK do Admin nhập hay Backend sinh, idempotencyKey, policy) — chỉ code
 * DTO/Retrofit sau khi Backend phát hành {@code REST_API_CONTRACT_M2_DRAFT.md}.</p>
 * <p>Kết quả không xác định (mất phản hồi) phải trả {@code Result.UNKNOWN_RESULT}; UI KHÔNG tự
 * gửi lại, chuyển đối soát (Spec §9.3 bước 5–6).</p>
 */
public interface CardIssueRepository {
    void issue(IssueCardDraft.Command command, RepoCallback<IssuedCard> cb);
}
