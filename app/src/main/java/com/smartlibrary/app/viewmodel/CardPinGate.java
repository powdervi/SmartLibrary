package com.smartlibrary.app.viewmodel;

import androidx.annotation.Nullable;

import com.smartlibrary.app.model.ChipStatus;
import com.smartlibrary.app.model.ProtectedProfile;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.repository.CardPinRepository;

import java.util.Arrays;

/**
 * Cổng dữ liệu bảo vệ của một Card Session (Master Spec §3.2, §9.2). Thuần Java, test được.
 * <ul>
 *   <li>Trước VERIFY_PIN thành công: chỉ trạng thái thẻ (GET_STATUS) — {@link #profile()} luôn null.</li>
 *   <li>VERIFY_PIN đúng → tự đọc GET_INFO → {@link Phase#UNLOCKED}.</li>
 *   <li>Đổi/đóng phiên, rút thẻ, phiên bị huỷ → {@link #reset} xoá hồ sơ khỏi bộ nhớ.</li>
 *   <li>Một request tại một thời điểm; callback trễ của phiên cũ bị bỏ qua.</li>
 *   <li>Không tự gửi lại VERIFY_PIN (mỗi lần sai trừ một lượt thử trên chip).</li>
 * </ul>
 * Khi {@code repo == null} (Backend chưa có API M2) cổng ở {@link Phase#UNAVAILABLE}.
 */
public final class CardPinGate {
    public enum Phase { UNAVAILABLE, LOCKED, VERIFYING, VERIFIED, LOADING_PROFILE, UNLOCKED, BLOCKED }

    public interface Listener {
        void onChanged();

        /** Lỗi làm phiên Card Session không còn dùng được (404 phiên, 5xx thẻ…) → ViewModel bỏ phiên. */
        void onSessionInvalid(Result<?> r);
    }

    private static final Listener NONE = new Listener() {
        @Override public void onChanged() {}

        @Override public void onSessionInvalid(Result<?> r) {}
    };

    @Nullable private final CardPinRepository repo;
    private Listener listener = NONE;
    private Phase phase;
    @Nullable private String sessionId;
    @Nullable private ProtectedProfile profile;
    @Nullable private String message;
    private int triesLeft = -1;
    private int generation;

    public CardPinGate(@Nullable CardPinRepository repo) {
        this.repo = repo;
        this.phase = repo == null ? Phase.UNAVAILABLE : Phase.LOCKED;
    }

    public void setListener(@Nullable Listener l) { listener = l == null ? NONE : l; }

    public Phase phase() { return phase; }

    public boolean isAvailable() { return repo != null; }

    /** Hồ sơ chip; chỉ khác null khi {@link Phase#UNLOCKED}. */
    @Nullable public ProtectedProfile profile() { return phase == Phase.UNLOCKED ? profile : null; }

    @Nullable public String message() { return message; }

    /** Lượt thử PIN còn lại theo lần đọc gần nhất (GET_STATUS hoặc phản hồi VERIFY_PIN); -1 nếu chưa biết. */
    public int triesLeft() { return triesLeft; }

    /** Gắn với phiên hiện tại. Phiên khác/không có phiên → xoá mọi dữ liệu bảo vệ. */
    public void bind(@Nullable String sid, @Nullable ChipStatus status) {
        if (sid == null || !sid.equals(sessionId)) reset();
        sessionId = sid;
        if (status != null && phase != Phase.UNLOCKED && phase != Phase.VERIFYING && phase != Phase.LOADING_PROFILE) {
            triesLeft = status.pinTriesLeft;
            if (ChipStatus.PIN_BLOCKED.equals(status.appletState) || status.pinTriesLeft <= 0) phase = Phase.BLOCKED;
        }
    }

    /** Xoá hồ sơ + trạng thái xác thực (rút thẻ, phiên mất, đăng xuất). */
    public void reset() {
        generation++;
        profile = null;
        message = null;
        triesLeft = -1;
        sessionId = null;
        phase = repo == null ? Phase.UNAVAILABLE : Phase.LOCKED;
        listener.onChanged();
    }

    /**
     * Gửi VERIFY_PIN. Mảng {@code pin} của người gọi được xoá ngay sau khi chuyển cho repository.
     * @return false nếu không gửi (không có phiên, đang bận, PIN sai định dạng, đã khoá).
     */
    public boolean verify(char[] pin) {
        try {
            if (repo == null || sessionId == null || phase != Phase.LOCKED) return false;
            if (!IssueCardDraft.isValidPin(pin)) {
                message = "PIN gồm 4–6 chữ số.";
                listener.onChanged();
                return false;
            }
            final int gen = ++generation;
            final String sid = sessionId;
            phase = Phase.VERIFYING;
            message = null;
            listener.onChanged();
            repo.verifyPin(sid, pin.clone(), r -> {
                if (gen != generation) return;
                if (r.isOk()) {
                    phase = Phase.VERIFIED;
                    loadProfile();
                    return;
                }
                if (!isPinError(r) && CardSessionLifecycle.invalidatesSession(r)) {
                    phase = Phase.LOCKED;
                    message = r.message;
                    listener.onChanged();
                    listener.onSessionInvalid(r);
                    return;
                }
                if (r.triesLeft >= 0) triesLeft = r.triesLeft;
                message = r.message;
                phase = isBlocked(r) ? Phase.BLOCKED : Phase.LOCKED;
                listener.onChanged();
            });
            return true;
        } finally {
            if (pin != null) Arrays.fill(pin, '\0');
        }
    }

    /** Đọc GET_INFO (tự gọi sau VERIFY_PIN; gọi lại khi lần đọc trước lỗi mạng). */
    public boolean loadProfile() {
        if (repo == null || sessionId == null || phase != Phase.VERIFIED) return false;
        final int gen = ++generation;
        phase = Phase.LOADING_PROFILE;
        listener.onChanged();
        repo.profile(sessionId, r -> {
            if (gen != generation) return;
            if (r.isOk() && r.data != null) {
                profile = r.data;
                message = null;
                phase = Phase.UNLOCKED;
                listener.onChanged();
            } else if (CardSessionLifecycle.invalidatesSession(r)) {
                phase = Phase.LOCKED;
                message = r.message;
                listener.onChanged();
                listener.onSessionInvalid(r);
            } else {
                phase = Phase.VERIFIED; // giữ trạng thái đã xác thực; cho phép đọc lại hồ sơ
                message = r.message;
                listener.onChanged();
            }
        });
        return true;
    }

    private static boolean isPinError(Result<?> r) { return Result.WRONG_PIN.equals(r.code) || isBlocked(r); }

    private static boolean isBlocked(Result<?> r) {
        return Result.PIN_BLOCKED.equals(r.code) || r.triesLeft == 0;
    }
}
