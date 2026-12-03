package com.smartlibrary.app.repository;

import com.smartlibrary.app.model.PinVerification;
import com.smartlibrary.app.model.ProtectedProfile;

/**
 * VERIFY_PIN + GET_INFO trong một Card Session — REST M2 DRAFT §3–4 (Backend 9c5f591):
 * {@code POST /api/v1/card-sessions/{id}/verify-pin}, {@code GET /api/v1/card-sessions/{id}/profile}.
 * Bản Remote: {@code repository/remote/RemoteCardPinRepository}.
 * <p>PIN truyền dạng {@code char[]}; bản cài đặt sao chép rồi xoá bộ đệm khi request kết thúc, không log,
 * không lưu, không tự gửi lại (mỗi lần gửi trừ một lượt thử trên chip).</p>
 */
public interface CardPinRepository {
    /**
     * Thành công: {@link PinVerification}. Lỗi: {@code Result.code} = {@code error.code} Backend
     * (CARD_PIN_INCORRECT, CARD_PIN_BLOCKED, CARD_NOT_ISSUED, CARD_DESTROYED, CARD_SESSION_NOT_FOUND…),
     * {@code Result.triesLeft} = {@code error.details.pinTriesLeft} nếu có.
     */
    void verifyPin(String sessionId, char[] pin, RepoCallback<PinVerification> cb);

    /** GET_INFO; trước VERIFY_PIN → 409 CARD_PIN_NOT_VERIFIED. */
    void profile(String sessionId, RepoCallback<ProtectedProfile> cb);
}
