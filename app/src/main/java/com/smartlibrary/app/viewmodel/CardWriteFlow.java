package com.smartlibrary.app.viewmodel;

import androidx.annotation.Nullable;

import com.smartlibrary.app.model.CardSession;
import com.smartlibrary.app.model.CardWriteResult;
import com.smartlibrary.app.model.ChipStatus;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.repository.RepoCallback;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Khung chung cho các lệnh GHI chip M3 qua Card Session (UNBLOCK, SET_INFO, SET_PHOTO) — cùng quy tắc với Đổi PIN
 * ({@link ChangePinFlow}, giữ nguyên không sửa). Java thuần → unit test được.
 * <ul>
 *   <li>Gắn với ĐÚNG phiên + thẻ lúc mở màn hình ({@link Target}: sessionId, đầu đọc, CardUID, CardID MySQL).</li>
 *   <li>Xác nhận → MỘT {@code GET /card-sessions/{id}/status} kiểm phiên (làm mới idle) → chỉ khi vẫn đúng phiên, CardUID,
 *       CardID, đúng trạng thái thẻ (và phiên PIN nếu lệnh cần) mới gửi đúng MỘT request ghi.</li>
 *   <li>Phiên hết hạn / đổi thẻ trước khi gửi → KHÔNG gửi; người dùng phải cắm lại thẻ (flow mới).</li>
 *   <li>Không bao giờ tự gửi lại (timeout, 5xx, mất mạng, {@code *_UNKNOWN}) → {@link State#UNKNOWN}, phiên bị bỏ.</li>
 * </ul>
 */
public abstract class CardWriteFlow {
    public enum State {
        /** Không đủ điều kiện mở (cờ tắt, không có phiên, thẻ chưa đăng ký…). */
        UNAVAILABLE,
        EDITING,
        CHECKING,
        SENDING,
        SUCCEEDED,
        /** Lỗi xác định, thẻ không đổi, người dùng có thể sửa rồi gửi lại. */
        REJECTED,
        /** PUK sai (UNBLOCK) — còn {@link #pukTriesLeft()} lượt. */
        WRONG_SECRET,
        /** Lệnh cần phiên PIN: chưa VERIFY_PIN hoặc Backend báo {@code CARD_PIN_NOT_VERIFIED}. */
        NEEDS_PIN,
        /** PIN bị khoá → cần PUK. */
        BLOCKED,
        /** Thẻ không hợp lệ cho lệnh này (trắng, đã huỷ, chưa đăng ký, không ACTIVE). */
        CARD_INVALID,
        /** Phiên mất / reader mất kết nối TRƯỚC khi lệnh ghi được gửi → cắm lại thẻ. Thẻ không đổi. */
        SESSION_LOST,
        /** Thẻ trong đầu đọc khác thẻ đã chọn → dừng. */
        CARD_CHANGED,
        /** Đã có thể gửi lệnh ghi nhưng không biết kết quả. Không tự thử lại. */
        UNKNOWN
    }

    /** Điều kiện trạng thái thẻ của lệnh. */
    public enum Requirement {
        /** Thẻ ACTIVE, còn lượt PIN và phiên đã VERIFY_PIN (SET_INFO, SET_PHOTO). */
        ACTIVE_PIN_SESSION,
        /** Thẻ ACTIVE hoặc PIN_BLOCKED, còn lượt PUK (UNBLOCK). */
        PUK
    }

    public interface Listener {
        void onChanged();

        /** Backend đã đóng phiên (404/MISMATCH/UNKNOWN/mất reader/5xx) → ViewModel bỏ phiên cục bộ. */
        void onSessionInvalid(Result<?> r);
    }

    /** Hỏi cổng PIN: phiên {@code sessionId} đã VERIFY_PIN chưa. */
    public interface PinSession {
        boolean verified(String sessionId);
    }

    public static final class Target {
        public final String sessionId;
        @Nullable public final String readerName;
        public final String cardUid;
        public final long cardId;

        public Target(String sessionId, @Nullable String readerName, String cardUid, long cardId) {
            this.sessionId = sessionId;
            this.readerName = readerName;
            this.cardUid = cardUid;
            this.cardId = cardId;
        }
    }

    /** Lỗi không cho phép gửi với trạng thái thẻ hiện tại. */
    static final class Refusal {
        final State state;
        final String message;

        Refusal(State state, String message) {
            this.state = state;
            this.message = message;
        }
    }

    protected final CardSessionLifecycle life;
    private final Requirement requirement;
    @Nullable private final PinSession pins;
    @Nullable protected final Target target;
    /** Tên thao tác để ghép thông điệp, vd "hồ sơ", "ảnh", "PIN mới". */
    private final String noun;
    @Nullable private Listener listener;

    protected State state;
    @Nullable protected String message;
    protected Map<String, String> fieldErrors = Collections.emptyMap();
    protected int pinTriesLeft = -1;
    protected int pukTriesLeft = -1;
    @Nullable protected CardWriteResult result;
    @Nullable private Result<?> lastError;
    private int posts;
    private int checks;

    protected CardWriteFlow(CardSessionLifecycle life, boolean enabled, String flag, Requirement requirement,
                            @Nullable PinSession pins, String noun) {
        this.life = life;
        this.requirement = requirement;
        this.pins = pins;
        this.noun = noun;
        CardSession s = life.session();
        ChipStatus c = s == null ? null : s.status;
        Target t = null;
        if (!enabled) {
            unavailable("Chức năng chưa bật (" + flag + ").");
        } else if (s == null || c == null) {
            unavailable("Chưa có phiên làm việc với thẻ. Vào Đầu đọc, cắm thẻ rồi mở lại.");
        } else {
            pinTriesLeft = c.pinTriesLeft;
            pukTriesLeft = c.pukTriesLeft;
            if (c.cardId == null && !ChipStatus.BLANK.equals(c.appletState)) {
                unavailable("Thẻ chưa có trong hồ sơ thư viện (MySQL) — không thao tác được.");
            } else {
                Refusal r = refusal(c, s.sessionId);
                if (r != null) {
                    state = r.state;
                    message = r.message;
                } else {
                    t = new Target(s.sessionId, s.readerName, c.cardUid, c.cardId);
                    state = State.EDITING;
                }
            }
        }
        target = t;
    }

    private void unavailable(String m) {
        state = State.UNAVAILABLE;
        message = m;
    }

    /** null = được phép gửi với trạng thái {@code c}. */
    @Nullable
    Refusal refusal(ChipStatus c, String sid) {
        if (ChipStatus.DESTROYED.equals(c.appletState)) {
            return new Refusal(State.CARD_INVALID, "Thẻ đã bị huỷ (nhập sai PUK quá số lần). Cần phát hành thẻ mới.");
        }
        if (ChipStatus.BLANK.equals(c.appletState)) {
            return new Refusal(State.CARD_INVALID, "Thẻ trắng (BLANK) chưa phát hành.");
        }
        if (requirement == Requirement.PUK) {
            if (!ChipStatus.ACTIVE.equals(c.appletState) && !ChipStatus.PIN_BLOCKED.equals(c.appletState)) {
                return new Refusal(State.CARD_INVALID, "Thẻ không ở trạng thái mở khoá được (" + c.appletState + ").");
            }
            if (c.pukTriesLeft == 0) return new Refusal(State.CARD_INVALID, "Đã hết lượt thử PUK — thẻ bị huỷ.");
            return null;
        }
        if (ChipStatus.PIN_BLOCKED.equals(c.appletState) || c.pinTriesLeft <= 0) {
            return new Refusal(State.BLOCKED, "PIN đã bị khoá. Mở khoá bằng PUK trước (Đầu đọc → Mở khoá bằng PUK).");
        }
        if (!ChipStatus.ACTIVE.equals(c.appletState)) {
            return new Refusal(State.CARD_INVALID, "Thẻ không ở trạng thái ACTIVE (" + c.appletState + ").");
        }
        if (pins == null || !pins.verified(sid)) {
            return new Refusal(State.NEEDS_PIN, "Cần xác thực PIN trên thẻ trước (Đầu đọc → Xác thực PIN), rồi mở lại.");
        }
        return null;
    }

    public void setListener(@Nullable Listener l) { listener = l; }

    public State state() { return state; }

    @Nullable public Target target() { return target; }

    @Nullable public String message() { return message; }

    public Map<String, String> fieldErrors() { return fieldErrors; }

    public int pinTriesLeft() { return pinTriesLeft; }

    public int pukTriesLeft() { return pukTriesLeft; }

    @Nullable public CardWriteResult result() { return result; }

    @Nullable public Result<?> lastError() { return lastError; }

    /** Số request GHI đã gửi. */
    public int posts() { return posts; }

    /** Số GET status kiểm phiên đã gửi. */
    public int checks() { return checks; }

    public boolean canSubmit() { return state == State.EDITING || state == State.REJECTED || state == State.WRONG_SECRET; }

    public boolean isBusy() { return state == State.CHECKING || state == State.SENDING; }

    // ---------- Cho lớp con ----------

    /** Lớp con giữ dữ liệu chờ gửi; xoá khi huỷ/lỗi kiểm phiên. */
    protected abstract void wipePending();

    /** Gửi đúng một request ghi với dữ liệu đang chờ (lớp con chuyển quyền sở hữu dữ liệu cho repository). */
    protected abstract void send(String sessionId, RepoCallback<CardWriteResult> cb);

    /** Xử lý mã lỗi riêng của lệnh; true = đã xử lý. */
    protected boolean onSpecificError(String code, Result<CardWriteResult> r) { return false; }

    /** Hook sau khi thành công. */
    protected void onSucceeded(CardWriteResult r) {}

    /** Báo lỗi ở ô nhập, không gửi gì. */
    protected final void rejectFields(Map<String, String> errors) {
        fieldErrors = errors;
        message = null;
        changed();
    }

    /**
     * Bắt đầu kiểm phiên rồi gửi. Lớp con đã lưu dữ liệu chờ trước khi gọi.
     * @return true nếu đã gửi GET kiểm phiên.
     */
    protected final boolean start() {
        if (!canSubmit() || target == null) { wipePending(); return false; }
        CardSession s = life.session();
        if (s == null || !target.sessionId.equals(s.sessionId)) {
            lose(State.SESSION_LOST, "Phiên làm việc với thẻ đã hết hạn hoặc đã đóng. Chưa gửi gì tới thẻ. "
                    + "Cắm lại thẻ, kiểm tra CardID rồi mở lại.");
            return false;
        }
        fieldErrors = Collections.emptyMap();
        message = null;
        lastError = null;
        state = State.CHECKING;
        final String sid = s.sessionId;
        if (!life.refresh(r -> onChecked(sid, r))) {
            wipePending();
            state = State.REJECTED;
            message = "Đầu đọc đang xử lý yêu cầu khác. Chưa gửi gì tới thẻ — thử lại sau giây lát.";
            changed();
            return false;
        }
        checks++;
        changed();
        return true;
    }

    /** Gọi khi phiên thay đổi (observer): phiên bị huỷ/đổi khi đang kiểm → dừng, không gửi. */
    public void sync() {
        if (state != State.CHECKING || target == null) return;
        CardSession s = life.session();
        if (s != null && target.sessionId.equals(s.sessionId) && life.isRefreshing()) return;
        lose(State.SESSION_LOST, "Phiên làm việc với thẻ đã đóng trong lúc kiểm tra. Chưa gửi gì tới thẻ. Cắm lại thẻ.");
    }

    private void onChecked(String sid, Result<?> r) {
        if (state != State.CHECKING || target == null) return;
        CardSession s = life.session();
        if (!r.isOk()) {
            lastError = r;
            if (s == null || !sid.equals(s.sessionId)) {
                lose(State.SESSION_LOST, "Phiên đã hết hạn hoặc thẻ không còn trong đầu đọc (" + r.message + "). "
                        + "Chưa gửi gì tới thẻ. Cắm lại thẻ, kiểm tra CardID rồi mở lại.");
            } else {
                wipePending();
                state = State.REJECTED;
                message = "Không kiểm tra được phiên (" + r.message + "). Chưa gửi gì tới thẻ — thử lại.";
                changed();
            }
            return;
        }
        ChipStatus c = s == null ? null : s.status;
        if (s == null || c == null || !target.sessionId.equals(s.sessionId)) {
            lose(State.SESSION_LOST, "Phiên đã thay đổi. Chưa gửi gì tới thẻ. Cắm lại thẻ.");
            return;
        }
        pinTriesLeft = c.pinTriesLeft;
        pukTriesLeft = c.pukTriesLeft;
        if (!target.cardUid.equals(c.cardUid) || c.cardId == null || c.cardId != target.cardId) {
            lose(State.CARD_CHANGED, "Thẻ trong đầu đọc (CardUID " + c.cardUid + ", CardID "
                    + (c.cardId == null ? "—" : "#" + c.cardId) + ") khác thẻ đã chọn. Đã dừng, chưa gửi gì tới thẻ.");
            return;
        }
        Refusal no = refusal(c, sid);
        if (no != null) {
            lose(no.state, no.message + " Chưa gửi gì tới thẻ.");
            return;
        }
        state = State.SENDING;
        posts++;
        changed();
        send(target.sessionId, this::onResult);
    }

    private void onResult(Result<CardWriteResult> r) {
        if (state != State.SENDING) return;
        if (r.isOk() && r.data != null) {
            result = r.data;
            if (r.data.pinTriesLeft >= 0) pinTriesLeft = r.data.pinTriesLeft;
            if (r.data.pukTriesLeft >= 0) pukTriesLeft = r.data.pukTriesLeft;
            state = State.SUCCEEDED;
            message = null;
            onSucceeded(r.data);
            changed();
            return;
        }
        lastError = r;
        if (r.triesLeft >= 0) pinTriesLeft = r.triesLeft;
        String code = r.code == null ? "" : r.code;
        if (onSpecificError(code, r)) return;
        switch (code) {
            case "VALIDATION_FAILED": case "CARD_PROFILE_NOT_ENCODABLE": case Result.INVALID:
                fieldErrors = new LinkedHashMap<>(r.fieldErrors);
                finish(State.REJECTED, r.message + " Thẻ không đổi.");
                return;
            case "CARD_PIN_NOT_VERIFIED":
                finish(State.NEEDS_PIN, "Thẻ báo chưa xác thực PIN nên không ghi " + noun + ". Về Đầu đọc, xác thực PIN rồi thử lại.");
                return;
            case "CARD_PIN_BLOCKED":
                pinTriesLeft = 0;
                finish(State.BLOCKED, "PIN đã bị khoá. Cần mở khoá bằng PUK.");
                return;
            case "CARD_NOT_REGISTERED": case "CARD_NOT_ACTIVE": case "CARD_NOT_ISSUED": case "CARD_DESTROYED":
                finish(State.CARD_INVALID, r.message);
                return;
            case "CARD_COMMAND_REJECTED":
                finish(State.REJECTED, "Thẻ từ chối lệnh (" + r.message + "). " + capital(noun) + " không đổi.");
                return;
            case "CARD_READER_BUSY":
                finish(State.REJECTED, r.message + " Chưa gửi tới thẻ.");
                return;
            case "CARD_SESSION_NOT_FOUND":
                lose(State.SESSION_LOST, "Phiên làm việc với thẻ đã hết hạn hoặc đã đóng. Thẻ không đổi. Cắm lại thẻ.");
                invalid(r);
                return;
            case "CARD_MISMATCH":
                lose(State.CARD_CHANGED, "Thẻ trong đầu đọc đã thay đổi. Phiên đã đóng, thẻ không đổi. Dừng thao tác.");
                invalid(r);
                return;
            case "CARD_NOT_PRESENT": case "CARD_READER_UNAVAILABLE": case "CARD_TIMEOUT": case "CARD_COMMUNICATION_FAILED":
                lose(State.SESSION_LOST, "Mất kết nối với đầu đọc/thẻ trước khi ghi (" + r.message + "). Thẻ không đổi. "
                        + "Kiểm tra đầu đọc rồi cắm lại thẻ.");
                invalid(r);
                return;
            case "CARD_WRITE_VERIFY_FAILED":
                // Contract M3: thẻ trả 9000 nhưng đọc lại không khớp → journal UNKNOWN. Không gửi lại; đối soát bằng đọc thẻ.
                lose(State.UNKNOWN, r.message);
                return;
            default:
                break;
        }
        if (code.endsWith("_UNKNOWN")) {
            lose(State.UNKNOWN, r.message);
            invalid(r);
            return;
        }
        if (Result.NETWORK.equals(code) || Result.BAD_RESPONSE.equals(code) || r.httpStatus >= 500) {
            lose(State.UNKNOWN, "Không nhận được kết quả từ máy chủ (" + r.message + "). Chưa thể xác định " + noun
                    + " đã được ghi lên thẻ hay chưa. KHÔNG thử lại tự động — rút thẻ, cắm lại và đọc thẻ để đối chiếu.");
            if (r.httpStatus >= 500) invalid(r);
            return;
        }
        finish(State.REJECTED, r.message);
    }

    private static String capital(String s) { return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1); }

    protected final void finish(State s, @Nullable String m) {
        state = s;
        message = m;
        changed();
    }

    protected final void lose(State s, String m) {
        wipePending();
        finish(s, m);
    }

    protected final void invalid(Result<?> r) { if (listener != null) listener.onSessionInvalid(r); }

    /** Rời màn hình: xoá dữ liệu chờ (đang kiểm phiên thì sẽ không gửi). */
    public void cancel() {
        boolean wasChecking = state == State.CHECKING;
        wipePending();
        if (wasChecking) state = State.REJECTED;
        listener = null;
    }

    protected final void changed() { if (listener != null) listener.onChanged(); }
}
