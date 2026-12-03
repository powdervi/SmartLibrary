package com.smartlibrary.app.repository;

import com.smartlibrary.app.model.ProtectedProfile;

/**
 * VERIFY_PIN + GET_INFO trong một Card Session (Master Spec §5.3, §6.4, §9.2).
 * <p><b>CHỜ HỢP ĐỒNG M2:</b> chưa có bản Remote — Backend chưa phát hành
 * {@code REST_API_CONTRACT_M2_DRAFT.md}. Endpoint dự kiến theo Spec
 * ({@code POST /card-sessions/{id}/verify-pin}, {@code GET /card-sessions/{id}/profile}) là ĐỀ XUẤT,
 * không được code DTO/Retrofit cho tới khi Backend chốt.</p>
 * <p>PIN truyền dạng {@code char[]}; bản cài đặt phải xoá mảng sau khi gửi, không log, không lưu.</p>
 */
public interface CardPinRepository {
    /** Thành công: Result.ok(null). Sai PIN: Result lỗi kèm {@code triesLeft} nếu Backend trả. */
    void verifyPin(String sessionId, char[] pin, RepoCallback<Void> cb);

    /** GET_INFO; chỉ hợp lệ sau verifyPin thành công trong cùng phiên. */
    void profile(String sessionId, RepoCallback<ProtectedProfile> cb);
}
