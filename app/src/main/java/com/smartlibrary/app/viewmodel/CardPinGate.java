package com.smartlibrary.app.viewmodel;

import androidx.annotation.Nullable;

import com.smartlibrary.app.model.ChipStatus;
import com.smartlibrary.app.model.PinVerification;
import com.smartlibrary.app.model.ProtectedProfile;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.repository.CardPinRepository;

import java.util.Arrays;

/**
 * Cổng dữ liệu bảo vệ của một Card Session (Master Spec §3.2, §9.2; REST M2 DRAFT §3–4). Thuần Java, test được.
 * <ul>
 *   <li>Trước VERIFY_PIN thành công: chỉ trạng thái thẻ (GET_STATUS) — {@link #profile()} luôn null.</li>
 *   <li>VERIFY_PIN 200 → tự đọc GET_INFO → {@link Phase#UNLOCKED}.</li>
 *   <li>422 CARD_PIN_INCORRECT: cập nhật {@code details.pinTriesLeft}, KHÔNG tự gửi lại; 0 lượt → BLOCKED.</li>
 *   <li>409 CARD_PIN_BLOCKED → BLOCKED; CARD_NOT_ISSUED → NOT_ISSUED; CARD_DESTROYED → DESTROYED.</li>
 *   <li>409 CARD_PIN_NOT_VERIFIED khi đọc hồ sơ → quay về LOCKED (phải nhập PIN lại).</li>
 *   <li>Phiên hỏng (404 CARD_SESSION_NOT_FOUND, CARD_MISMATCH, 403, 5xx) → báo ViewModel bỏ phiên.</li>
 *   <li>Đổi/đóng phiên, Eject → {@link #reset} xoá hồ sơ khỏi bộ nhớ; callback trễ của phiên cũ bị bỏ qua.</li>
 *   <li>Lỗi mạng khi VERIFY: không biết lượt thử đã bị trừ chưa → báo đọc lại trạng thái, không gửi lại.</li>
 * </ul>
 * Khi {@code repo == null} (cờ {@code smartlib.remoteCardPin=false}) cổng ở {@link Phase#UNAVAILABLE}.
 */
public final class CardPinGate {
    public enum Phase { UNAVAILABLE, LOCKED, VERIFYING, VERIFIED, LOADING_PROFILE, UNLOCKED, BLOCKED, NOT_ISSUED, DESTROYED }

    public static final String PIN_INCORRECT = "CARD_PIN_INCORRECT";
    public static final String PIN_BLOCKED = "CARD_PIN_BLOCKED";
    public static final String NOT_ISSUED = "CARD_NOT_ISSUED";
    public static final String DESTROYED = "CARD_DESTROYED";
    public static final String PIN_NOT_VERIFIED = "CARD_PIN_NOT_VERIFIED";

    public interface Listener {
        void onChanged();

        /** Lỗi làm phiên Card Session không còn dùng được → ViewModel bỏ phiên (DELETE best-effort). */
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
        this.phase = idle();
    }

    private Phase idle() { return repo == null ? Phase.UNAVAILABLE : Phase.LOCKED; }

    public void setListener(@Nullable Listener l) { listener = l == null ? NONE : l; }

    public Phase phase() { return phase; }

    public boolean isAvailable() { return repo != null; }

    /** Hồ sơ chip; chỉ khác null khi {@link Phase#UNLOCKED}. */
    @Nullable public ProtectedProfile profile() { return phase == Phase.UNLOCKED ? profile : null; }

    @Nullable public String message() { return message; }

    /** Lượt thử PIN còn lại theo lần đọc gần nhất (GET_STATUS, VERIFY_PIN hoặc error.details); -1 nếu chưa biết. */
    public int triesLeft() { return triesLeft; }

    /** Đang có request VERIFY_PIN/GET_INFO. */
    public boolean isBusy() { return phase == Phase.VERIFYING || phase == Phase.LOADING_PROFILE; }

    /** Gắn với phiên hiện tại. Phiên khác/không có phiên → xoá mọi dữ liệu bảo vệ. */
    public void bind(@Nullable String sid, @Nullable ChipStatus status) {
        if (sid == null || !sid.equals(sessionId)) {
            boolean had = sessionId != null || profile != null || phase != idle();
            clear();
            if (had) listener.onChanged();
        }
        sessionId = sid;
        if (sid == null || status == null || repo == null) return;
        if (isBusy() || phase == Phase.UNLOCKED || phase == Phase.VERIFIED) return;
        triesLeft = status.pinTriesLeft;
        if (ChipStatus.BLANK.equals(status.appletState)) phase = Phase.NOT_ISSUED;
        else if (ChipStatus.DESTROYED.equals(status.appletState)) phase = Phase.DESTROYED;
        else if (ChipStatus.PIN_BLOCKED.equals(status.appletState) || status.pinTriesLeft <= 0) phase = Phase.BLOCKED;
        else if (phase == Phase.NOT_ISSUED || phase == Phase.DESTROYED || phase == Phase.BLOCKED) phase = Phase.LOCKED;
    }

    /** Xoá hồ sơ + trạng thái xác thực (Eject, phiên mất, đăng xuất). */
    public void reset() {
        clear();
        listener.onChanged();
    }

    private void clear() {
        generation++;
        profile = null;
        message = null;
        triesLeft = -1;
        sessionId = null;
        phase = idle();
    }

    /**
     * Gửi VERIFY_PIN đúng một lần. Mảng {@code pin} của người gọi được xoá ngay.
     * @return false nếu không gửi (không có phiên, đang bận, PIN sai định dạng, thẻ không ở trạng thái nhập PIN).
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
            phase = Phase.VERIFYING;
            message = null;
            listener.onChanged();
            repo.verifyPin(sessionId, pin.clone(), r -> {
                if (gen != generation) return;
                onVerify(r);
            });
            return true;
        } finally {
            if (pin != null) Arrays.fill(pin, '\0');
        }
    }

    private void onVerify(Result<PinVerification> r) {
        if (r.isOk() && r.data != null) {
            if (r.data.pinTriesLeft >= 0) triesLeft = r.data.pinTriesLeft;
            phase = Phase.VERIFIED;
            loadProfile();
            return;
        }
        if (r.triesLeft >= 0) triesLeft = r.triesLeft;
        message = r.message;
        String code = r.code == null ? "" : r.code;
        switch (code) {
            case PIN_INCORRECT: case Result.WRONG_PIN:
                phase = triesLeft == 0 ? Phase.BLOCKED : Phase.LOCKED;
                if (phase == Phase.LOCKED && triesLeft > 0) message = r.message + " Còn " + triesLeft + " lần thử.";
                break;
            case PIN_BLOCKED: case Result.PIN_BLOCKED:
                triesLeft = 0;
                phase = Phase.BLOCKED;
                break;
            case NOT_ISSUED: phase = Phase.NOT_ISSUED; break;
            case DESTROYED: phase = Phase.DESTROYED; break;
            case Result.NETWORK:
                // Có thể request đã tới thẻ: không biết lượt thử đã bị trừ chưa → không gửi lại.
                phase = Phase.LOCKED;
                message = r.message + " Chưa rõ PIN đã được gửi tới thẻ hay chưa — đọc lại trạng thái thẻ trước khi thử lại.";
                break;
            default:
                phase = Phase.LOCKED;
                if (CardSessionLifecycle.invalidatesSession(r)) {
                    listener.onChanged();
                    listener.onSessionInvalid(r);
                    return;
                }
        }
        listener.onChanged();
    }

    /**
     * CHANGE_PIN 200 với {@code pinVerified=true} (M3-PIN-B1): Backend/Applet đã xác thực phiên bằng PIN mới → chuyển
     * VERIFIED để người dùng có thể đọc GET_INFO mà không nhập PIN lại. Không gửi request nào; chỉ áp dụng cho đúng phiên.
     */
    public boolean adoptVerified(@Nullable String sid, int pinTriesLeft) {
        if (repo == null || sid == null || !sid.equals(sessionId) || isBusy()) return false;
        generation++;
        profile = null;
        if (pinTriesLeft >= 0) triesLeft = pinTriesLeft;
        message = "PIN vừa được đổi — phiên đã xác thực bằng PIN mới.";
        phase = Phase.VERIFIED;
        listener.onChanged();
        return true;
    }

    /** Phiên {@code sid} đã VERIFY_PIN (VERIFIED/UNLOCKED, hoặc đang đọc hồ sơ sau khi xác thực). */
    public boolean isVerifiedFor(@Nullable String sid) {
        return repo != null && sid != null && sid.equals(sessionId)
                && (phase == Phase.VERIFIED || phase == Phase.UNLOCKED || phase == Phase.LOADING_PROFILE);
    }

    /**
     * M3 UNBLOCK thành công: Applet kết thúc phiên PIN → xoá hồ sơ, về LOCKED (phải VERIFY_PIN bằng PIN mới). Không gửi
     * request. Lượt PIN đặt lại theo phản hồi.
     */
    public boolean afterUnblock(@Nullable String sid, int pinTriesLeft) {
        if (repo == null || sid == null || !sid.equals(sessionId)) return false;
        generation++;
        profile = null;
        triesLeft = pinTriesLeft >= 0 ? pinTriesLeft : 3;
        message = "Đã mở khoá bằng PUK. Xác thực bằng PIN MỚI để đọc dữ liệu trên thẻ.";
        phase = Phase.LOCKED;
        listener.onChanged();
        return true;
    }

    /** M3 SET_INFO thành công: đọc lại GET_INFO (một lệnh đọc) để hiển thị đúng dữ liệu trên chip. */
    public boolean rereadAfterWrite(@Nullable String sid) {
        if (repo == null || sid == null || !sid.equals(sessionId) || isBusy()) return false;
        if (phase != Phase.UNLOCKED && phase != Phase.VERIFIED) return false;
        phase = Phase.VERIFIED;
        return loadProfile();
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
            } else if (PIN_NOT_VERIFIED.equals(r.code)) {
                profile = null;
                message = r.message;
                phase = Phase.LOCKED; // Backend đã xoá cờ PIN → phải nhập PIN lại
            } else if (CardSessionLifecycle.invalidatesSession(r)) {
                profile = null;
                message = r.message;
                phase = Phase.LOCKED;
                listener.onChanged();
                listener.onSessionInvalid(r);
                return;
            } else {
                phase = Phase.VERIFIED; // vẫn đã xác thực; cho phép đọc lại hồ sơ, không gửi lại VERIFY_PIN
                message = r.message;
            }
            listener.onChanged();
        });
        return true;
    }
}
