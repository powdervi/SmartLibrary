package com.smartlibrary.app.repository;

import com.smartlibrary.app.model.CardWriteResult;

/**
 * M3 — các lệnh chip còn lại qua Card Session (Master Spec §5.3): UNBLOCK (2C), SET_INFO (31), SET_PHOTO (33),
 * GET_PHOTO (32). Android chỉ gọi REST; Backend lo APDU. Không có bản mock: khi cờ tắt, provider trả null.
 */
public interface CardDataRepository {
    /** {@code POST /card-sessions/{id}/unblock}. Hai mảng của người gọi bị ghi đè ngay. */
    void unblock(String sessionId, char[] puk, char[] newPin, RepoCallback<CardWriteResult> cb);

    /** {@code PATCH /card-sessions/{id}/profile} (SET_INFO 84B). {@code birthDate} dạng {@code yyyy-MM-dd}. */
    void updateProfile(String sessionId, String fullName, String birthDate, String classDepartment,
                       RepoCallback<CardWriteResult> cb);

    /** {@code PUT /card-sessions/{id}/photo} — JPEG 1..3072 byte. */
    void writePhoto(String sessionId, byte[] jpeg, RepoCallback<CardWriteResult> cb);

    /** {@code GET /card-sessions/{id}/photo} — byte JPEG đọc từ chip (đã kiểm SOI/EOI, ≤ 3072 B). */
    void readPhoto(String sessionId, RepoCallback<byte[]> cb);
}
