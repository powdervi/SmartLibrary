package com.smartlibrary.app.viewmodel;

import androidx.annotation.Nullable;

import com.smartlibrary.app.model.CardWriteResult;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.repository.CardDataRepository;
import com.smartlibrary.app.repository.RepoCallback;
import com.smartlibrary.app.utils.Jpeg;

import java.util.Arrays;
import java.util.Collections;

/**
 * Ghi ảnh lên chip — {@code PUT /card-sessions/{id}/photo}. Android nén JPEG ≤ 3072 B; Backend chia khối 240 B
 * (APDU 33, P1P2 = 0000..000C). Cần phiên đã VERIFY_PIN. Gián đoạn giữa chừng → ảnh trên chip chưa hoàn chỉnh; chỉ người
 * dùng mới ghi lại (từ khối 0); kết quả không rõ → UNKNOWN, không tự gửi lại.
 */
public final class PhotoWriteFlow extends CardWriteFlow {
    @Nullable private final CardDataRepository repo;
    @Nullable private byte[] pending;
    @Nullable private byte[] sent;

    public PhotoWriteFlow(CardSessionLifecycle life, @Nullable CardDataRepository repo, @Nullable PinSession pins) {
        super(life, repo != null, "smartlib.remoteCardPhoto", Requirement.ACTIVE_PIN_SESSION, pins, "ảnh");
        this.repo = repo;
    }

    /** @return true nếu đã bắt đầu kiểm phiên. */
    public boolean submit(@Nullable byte[] jpeg) {
        if (!canSubmit() || repo == null) return false;
        if (!Jpeg.fitsChip(jpeg)) {
            rejectFields(Collections.singletonMap("photo", "Ảnh phải là JPEG 1–" + Jpeg.MAX_CHIP_BYTES + " byte"));
            return false;
        }
        pending = jpeg.clone();
        return start();
    }

    /** Ảnh vừa ghi thành công (để đọc lại GET_PHOTO và so khớp); null nếu chưa thành công. */
    @Nullable
    public byte[] written() { return state == State.SUCCEEDED && sent != null ? sent.clone() : null; }

    @Override
    protected void wipePending() { pending = null; }

    @Override
    protected void send(String sessionId, RepoCallback<CardWriteResult> cb) {
        byte[] p = pending;
        pending = null;
        if (repo == null || p == null) return;
        sent = p;
        repo.writePhoto(sessionId, p, cb);
    }

    @Override
    protected boolean onSpecificError(String code, Result<CardWriteResult> r) {
        switch (code) {
            case "CARD_PHOTO_INCOMPLETE":
                finish(State.REJECTED, r.message + " Bấm Ghi ảnh để ghi lại từ đầu.");
                return true;
            case "CARD_PHOTO_TOO_LARGE": case "CARD_PHOTO_INVALID":
                finish(State.REJECTED, r.message);
                return true;
            default:
                return false;
        }
    }

    boolean sameAsSentForTest(byte[] b) { return Arrays.equals(sent, b); }
}
