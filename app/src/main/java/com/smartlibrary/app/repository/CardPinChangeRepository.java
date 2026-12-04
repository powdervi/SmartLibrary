package com.smartlibrary.app.repository;

import com.smartlibrary.app.model.PinChange;

/**
 * CHANGE_PIN trên Card Session (M3-PIN-B1): {@code POST /api/v1/card-sessions/{id}/change-pin}. Backend tự
 * VERIFY_PIN(cũ) rồi CHANGE_PIN trong cùng một đơn vị CardGateway → Android KHÔNG gọi verify-pin trước.
 * <p>Đổi PIN của thẻ Java Card — KHÔNG phải mật khẩu đăng nhập ứng dụng.</p>
 */
public interface CardPinChangeRepository {
    /**
     * Gửi đúng MỘT request; không bao giờ tự gửi lại. Hai mảng PIN của người gọi bị ghi đè ('\0') ngay sau khi dựng
     * request (kể cả khi lỗi). Lỗi: {@code Result.code} = {@code error.code} Backend, {@code Result.triesLeft} =
     * {@code details.pinTriesLeft} nếu có.
     */
    void changePin(String sessionId, char[] oldPin, char[] newPin, RepoCallback<PinChange> cb);
}
