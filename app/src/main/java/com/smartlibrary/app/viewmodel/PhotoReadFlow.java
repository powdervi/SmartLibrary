package com.smartlibrary.app.viewmodel;

import androidx.annotation.Nullable;

import com.smartlibrary.app.model.CardSession;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.repository.CardDataRepository;

import java.util.Arrays;

/**
 * Đọc ảnh TỪ CHIP — {@code GET /card-sessions/{id}/photo} (APDU 32, Backend ghép các khối). Lệnh đọc: an toàn để người
 * dùng bấm đọc lại, nhưng chỉ một request mỗi lúc và chỉ trên phiên đã VERIFY_PIN. Ảnh không phải JPEG hợp lệ ≤ 3072 B
 * → không hiển thị.
 */
public final class PhotoReadFlow {
    public enum State { UNAVAILABLE, IDLE, LOADING, LOADED, EMPTY, NEEDS_PIN, FAILED, SESSION_LOST }

    private final CardSessionLifecycle life;
    @Nullable private final CardDataRepository repo;
    @Nullable private final CardWriteFlow.PinSession pins;
    @Nullable private final String sessionId;
    @Nullable private CardWriteFlow.Listener listener;
    private State state;
    @Nullable private String message;
    @Nullable private byte[] photo;
    private int reads;
    private int generation;

    public PhotoReadFlow(CardSessionLifecycle life, @Nullable CardDataRepository repo, @Nullable CardWriteFlow.PinSession pins) {
        this.life = life;
        this.repo = repo;
        this.pins = pins;
        CardSession s = life.session();
        sessionId = s == null ? null : s.sessionId;
        if (repo == null) { state = State.UNAVAILABLE; message = "Đọc ảnh chip chưa bật (smartlib.remoteCardPhoto)."; }
        else if (s == null) { state = State.UNAVAILABLE; message = "Chưa có phiên làm việc với thẻ."; }
        else state = State.IDLE;
    }

    public void setListener(@Nullable CardWriteFlow.Listener l) { listener = l; }

    public State state() { return state; }

    @Nullable public String message() { return message; }

    @Nullable public byte[] photo() { return photo == null ? null : photo.clone(); }

    public int reads() { return reads; }

    public boolean isBusy() { return state == State.LOADING; }

    /** Ảnh đọc được trùng byte với {@code expected}. */
    public boolean matches(@Nullable byte[] expected) { return photo != null && expected != null && Arrays.equals(photo, expected); }

    /** @return true nếu đã gửi GET. */
    public boolean read() {
        if (repo == null || sessionId == null || state == State.LOADING || state == State.UNAVAILABLE || state == State.SESSION_LOST) {
            return false;
        }
        CardSession s = life.session();
        if (s == null || !sessionId.equals(s.sessionId)) {
            state = State.SESSION_LOST;
            message = "Phiên làm việc với thẻ đã đóng. Cắm lại thẻ.";
            photo = null;
            changed();
            return false;
        }
        if (pins == null || !pins.verified(sessionId)) {
            state = State.NEEDS_PIN;
            message = "Ảnh trên chip chỉ đọc được sau khi xác thực PIN (Đầu đọc → Xác thực PIN).";
            changed();
            return false;
        }
        final int gen = ++generation;
        state = State.LOADING;
        message = null;
        reads++;
        changed();
        repo.readPhoto(sessionId, r -> { if (gen == generation) onRead(r); });
        return true;
    }

    private void onRead(Result<byte[]> r) {
        if (r.isOk() && r.data != null) {
            photo = r.data;
            state = State.LOADED;
            message = null;
        } else {
            photo = null;
            String code = r.code == null ? "" : r.code;
            if ("CARD_PHOTO_NOT_FOUND".equals(code)) {
                state = State.EMPTY;
                message = "Chip chưa có ảnh (hoặc lần ghi trước chưa hoàn chỉnh).";
            } else if ("CARD_PIN_NOT_VERIFIED".equals(code)) {
                state = State.NEEDS_PIN;
                message = "Thẻ báo chưa xác thực PIN. Về Đầu đọc, xác thực PIN rồi đọc lại.";
            } else if ("CARD_RESPONSE_INVALID".equals(code)) {
                // Contract M3 §5: độ dài/khối ảnh trên chip sai → ảnh hỏng; phiên vẫn dùng được.
                state = State.FAILED;
                message = "Ảnh trên chip không đọc được trọn vẹn (độ dài/khối sai). Có thể ghi lại ảnh.";
            } else if (Result.BAD_RESPONSE.equals(code)) {
                state = State.FAILED;
                message = "Dữ liệu ảnh nhận được không phải JPEG hợp lệ ≤ 3.072 byte hoặc sai SHA-256 — không hiển thị.";
            } else if (CardSessionLifecycle.invalidatesSession(r)) {
                state = State.SESSION_LOST;
                message = r.message;
                changed();
                if (listener != null) listener.onSessionInvalid(r);
                return;
            } else {
                state = State.FAILED;
                message = r.message;
            }
        }
        changed();
    }

    /** Rời màn hình / Eject: bỏ ảnh khỏi bộ nhớ, bỏ qua phản hồi trễ. */
    public void clear() {
        generation++;
        photo = null;
        if (state == State.LOADING || state == State.LOADED) state = State.IDLE;
        listener = null;
    }

    private void changed() { if (listener != null) listener.onChanged(); }
}
