package com.smartlibrary.app.repository;

import androidx.annotation.Nullable;

import com.smartlibrary.app.model.CardSession;
import com.smartlibrary.app.model.ChipStatus;
import com.smartlibrary.app.model.VirtualReader;

import java.util.List;

/**
 * Card Session trước VERIFY_PIN (ADMIN): Backend mở kết nối PC/SC, SELECT + GET_STATUS.
 * Android KHÔNG gửi APDU; mọi lệnh thẻ đi qua REST.
 */
public interface CardSessionRepository {
    /** GET /api/v1/virtual-readers */
    void readers(RepoCallback<List<VirtualReader>> cb);

    /** POST /api/v1/card-sessions — readerName null = đầu đọc Backend đã cấu hình. */
    void open(@Nullable String readerName, RepoCallback<CardSession> cb);

    /** GET /api/v1/card-sessions/{id}/status — GET_STATUS trên cùng kết nối. */
    void status(String sessionId, RepoCallback<ChipStatus> cb);

    /** DELETE /api/v1/card-sessions/{id} — reset thẻ, giải phóng đầu đọc. */
    void close(String sessionId, RepoCallback<Void> cb);
}
