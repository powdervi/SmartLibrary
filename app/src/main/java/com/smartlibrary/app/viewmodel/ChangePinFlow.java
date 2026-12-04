package com.smartlibrary.app.viewmodel;

import androidx.annotation.Nullable;

import com.smartlibrary.app.model.CardSession;
import com.smartlibrary.app.model.ChipStatus;
import com.smartlibrary.app.model.PinChange;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.network.dto.ChangePinBody;
import com.smartlibrary.app.repository.CardPinChangeRepository;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Đổi PIN thẻ Java Card qua REST (M3-PIN-B1: {@code POST /card-sessions/{id}/change-pin}). Java thuần → unit test được.
 * Đây là PIN của THẺ, không phải mật khẩu đăng nhập ứng dụng.
 * <ul>
 *   <li>Gắn với ĐÚNG phiên + thẻ lúc mở màn hình ({@link Target}: sessionId, đầu đọc, CardUID, CardID MySQL). Chỉ mở
 *       được khi thẻ ACTIVE, còn lượt PIN và đã có CardID trong MySQL.</li>
 *   <li>Bấm xác nhận → MỘT {@code GET /card-sessions/{id}/status} kiểm phiên (cũng làm mới idle 2 phút) → chỉ khi vẫn
 *       đúng phiên, đúng CardUID + CardID, ACTIVE mới gửi đúng MỘT POST. Phiên hết hạn/đổi thẻ → KHÔNG gửi thao tác ghi;
 *       người dùng phải Insert lại (mở flow mới, kiểm lại CardID).</li>
 *   <li>Không bao giờ tự gửi lại (timeout, 5xx, mất mạng, UNKNOWN). Mỗi lần gửi có thể trừ một lượt PIN.</li>
 *   <li>PIN chỉ ở {@code char[]}: chép vào bản riêng lúc xác nhận, giao cho repository (bị ghi đè khi dựng body) hoặc
 *       ghi đè khi huỷ/lỗi kiểm phiên. Không có getter PIN, không log.</li>
 * </ul>
 */
public final class ChangePinFlow {
    public enum State {
        /** Không đủ điều kiện mở (không có phiên, thẻ không ACTIVE, chưa đăng ký, cờ tắt). */
        UNAVAILABLE,
        EDITING,
        /** Đang GET status kiểm phiên trước khi gửi. */
        CHECKING,
        SENDING,
        SUCCEEDED,
        /** 422 PIN hiện tại sai → còn {@link #triesLeft()} lượt; sửa rồi gửi lại do người dùng. */
        WRONG_PIN,
        /** Lỗi xác định, PIN không đổi, có thể thử lại (400, thẻ từ chối, chưa kiểm được phiên do mạng…). */
        REJECTED,
        /** PIN đã bị khoá → cần PUK (chưa có ở M3-PIN). */
        BLOCKED,
        /** Thẻ không hợp lệ để đổi PIN (chưa đăng ký / không ACTIVE / chưa phát hành / đã huỷ). */
        CARD_INVALID,
        /** Phiên hết hạn/đóng hoặc reader mất kết nối trước khi CHANGE_PIN được gửi → Insert lại. PIN chưa đổi. */
        SESSION_LOST,
        /** Thẻ trong đầu đọc khác thẻ đã chọn → dừng. */
        CARD_CHANGED,
        /** Đã có thể gửi CHANGE_PIN nhưng không biết kết quả → PIN cũ HOẶC mới. Không thử lại tự động. */
        UNKNOWN
    }

    public interface Listener {
        void onChanged();

        /** Backend đã đóng phiên (404/MISMATCH/UNKNOWN/mất reader/5xx) → ViewModel bỏ phiên cục bộ. */
        void onSessionInvalid(Result<?> r);
    }

    /** Phiên + thẻ đã chọn khi mở màn hình. */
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

    public static final String F_OLD = "oldPin";
    public static final String F_NEW = "newPin";
    public static final String F_CONFIRM = "confirm";

    private final CardSessionLifecycle life;
    @Nullable private final CardPinChangeRepository repo;
    @Nullable private final Target target;
    private Listener listener;

    private State state;
    @Nullable private String message;
    private Map<String, String> fieldErrors = Collections.emptyMap();
    private int triesLeft;
    @Nullable private PinChange result;
    @Nullable private Result<?> lastError;
    private int posts;
    private int checks;
    @Nullable private char[] pendingOld;
    @Nullable private char[] pendingNew;

    /** Chụp phiên hiện tại của {@code life} làm {@link Target}. */
    public ChangePinFlow(CardSessionLifecycle life, @Nullable CardPinChangeRepository repo) {
        this.life = life;
        this.repo = repo;
        CardSession s = life.session();
        ChipStatus c = s == null ? null : s.status;
        if (repo == null) {
            target = null;
            unavailable("Đổi PIN qua Backend chưa bật (smartlib.remoteCardPinChange).");
        } else if (s == null || c == null) {
            target = null;
            unavailable("Chưa có phiên làm việc với thẻ. Vào Đầu đọc, cắm thẻ rồi mở lại.");
        } else if (!ChipStatus.ACTIVE.equals(c.appletState) || c.pinTriesLeft <= 0) {
            target = null;
            triesLeft = c.pinTriesLeft;
            if (ChipStatus.PIN_BLOCKED.equals(c.appletState) || c.pinTriesLeft <= 0) {
                state = State.BLOCKED;
                message = "PIN đã bị khoá. Cần mở khoá bằng PUK (Đầu đọc → Mở khoá PIN bằng PUK).";
            } else {
                unavailable("Thẻ không ở trạng thái ACTIVE (" + c.appletState + "). Chỉ đổi PIN cho thẻ đã phát hành.");
            }
        } else if (c.cardId == null) {
            target = null;
            unavailable("Thẻ chưa có trong hồ sơ thư viện (MySQL) — không đổi PIN được.");
        } else {
            target = new Target(s.sessionId, s.readerName, c.cardUid, c.cardId);
            triesLeft = c.pinTriesLeft;
            state = State.EDITING;
        }
    }

    private void unavailable(String m) {
        state = State.UNAVAILABLE;
        message = m;
    }

    public void setListener(@Nullable Listener l) { listener = l; }

    public State state() { return state; }

    @Nullable public Target target() { return target; }

    @Nullable public String message() { return message; }

    public Map<String, String> fieldErrors() { return fieldErrors; }

    /** Lượt thử PIN còn lại theo lần đọc gần nhất; -1 nếu chưa biết. */
    public int triesLeft() { return triesLeft; }

    @Nullable public PinChange result() { return result; }

    @Nullable public Result<?> lastError() { return lastError; }

    /** Số POST change-pin đã gửi. */
    public int posts() { return posts; }

    /** Số GET status kiểm phiên đã gửi. */
    public int checks() { return checks; }

    public boolean canSubmit() { return state == State.EDITING || state == State.WRONG_PIN || state == State.REJECTED; }

    public boolean isBusy() { return state == State.CHECKING || state == State.SENDING; }

    /** Kiểm phía client (Backend: 4–6 số ASCII, mới ≠ cũ; nhập lại do UI). Rỗng = hợp lệ. Không giữ tham chiếu. */
    public static Map<String, String> validate(char[] oldPin, char[] newPin, char[] confirm) {
        Map<String, String> e = new LinkedHashMap<>();
        if (!ChangePinBody.isPin(oldPin)) e.put(F_OLD, "PIN hiện tại gồm 4–6 chữ số");
        if (!ChangePinBody.isPin(newPin)) e.put(F_NEW, "PIN mới gồm 4–6 chữ số");
        else if (Arrays.equals(oldPin, newPin)) e.put(F_NEW, "PIN mới phải khác PIN hiện tại");
        if (!Arrays.equals(newPin, confirm)) e.put(F_CONFIRM, "Nhập lại PIN mới không khớp");
        return e;
    }

    /**
     * Xác nhận đổi PIN. Ba mảng của người gọi LUÔN bị ghi đè. Hợp lệ → kiểm phiên (GET) → nếu đạt mới gửi POST.
     * @return true nếu đã bắt đầu (đã gửi GET kiểm phiên).
     */
    public boolean submit(char[] oldPin, char[] newPin, char[] confirm) {
        try {
            if (!canSubmit() || target == null || repo == null) return false;
            Map<String, String> errors = validate(oldPin, newPin, confirm);
            if (!errors.isEmpty()) {
                fieldErrors = errors;
                message = null;
                changed();
                return false;
            }
            CardSession s = life.session();
            if (s == null || !target.sessionId.equals(s.sessionId)) {
                // Phiên đã mất trước khi xác nhận: KHÔNG gửi thao tác ghi.
                lose(State.SESSION_LOST, "Phiên làm việc với thẻ đã hết hạn hoặc đã đóng. PIN chưa được gửi. "
                        + "Cắm lại thẻ, kiểm tra CardID rồi mở lại Đổi PIN.");
                return false;
            }
            fieldErrors = Collections.emptyMap();
            message = null;
            lastError = null;
            pendingOld = oldPin.clone();
            pendingNew = newPin.clone();
            state = State.CHECKING;
            final String sid = s.sessionId;
            boolean started = life.refresh(r -> onChecked(sid, r));
            if (!started) {
                wipePending();
                state = State.REJECTED;
                message = "Đầu đọc đang xử lý yêu cầu khác. PIN chưa được gửi — thử lại sau giây lát.";
                changed();
                return false;
            }
            checks++;
            changed();
            return true;
        } finally {
            Arrays.fill(oldPin, '\0');
            Arrays.fill(newPin, '\0');
            Arrays.fill(confirm, '\0');
        }
    }

    /**
     * Gọi mỗi khi phiên thay đổi (observer). Nếu phiên bị huỷ/đổi trong lúc đang kiểm, lifecycle bỏ callback cũ →
     * flow tự dừng (không gửi) thay vì treo ở CHECKING.
     */
    public void sync() {
        if (state != State.CHECKING || target == null) return;
        CardSession s = life.session();
        if (s != null && target.sessionId.equals(s.sessionId) && life.isRefreshing()) return;
        if (pendingOld == null) return; // callback đã xử lý
        lose(State.SESSION_LOST, "Phiên làm việc với thẻ đã đóng trong lúc kiểm tra. PIN chưa được gửi. Cắm lại thẻ.");
    }

    private void onChecked(String sid, Result<?> r) {
        if (state != State.CHECKING || pendingOld == null || pendingNew == null || target == null) return;
        CardSession s = life.session();
        if (!r.isOk()) {
            lastError = r;
            if (s == null || !sid.equals(s.sessionId)) {
                lose(State.SESSION_LOST, "Phiên đã hết hạn hoặc thẻ không còn trong đầu đọc (" + r.message + "). "
                        + "PIN chưa được gửi. Cắm lại thẻ, kiểm tra CardID rồi mở lại Đổi PIN.");
            } else {
                wipePending();
                state = State.REJECTED;
                message = "Không kiểm tra được phiên (" + r.message + "). PIN chưa được gửi — thử lại.";
                changed();
            }
            return;
        }
        ChipStatus c = s == null ? null : s.status;
        if (s == null || c == null || !target.sessionId.equals(s.sessionId)) {
            lose(State.SESSION_LOST, "Phiên đã thay đổi. PIN chưa được gửi. Cắm lại thẻ.");
            return;
        }
        triesLeft = c.pinTriesLeft;
        if (!target.cardUid.equals(c.cardUid) || c.cardId == null || c.cardId != target.cardId) {
            lose(State.CARD_CHANGED, "Thẻ trong đầu đọc (CardUID " + c.cardUid + ", CardID "
                    + (c.cardId == null ? "—" : "#" + c.cardId) + ") khác thẻ đã chọn. Đã dừng, PIN chưa được gửi.");
            return;
        }
        if (ChipStatus.PIN_BLOCKED.equals(c.appletState) || c.pinTriesLeft <= 0) {
            lose(State.BLOCKED, "PIN đã bị khoá. Cần mở khoá bằng PUK (Đầu đọc → Mở khoá PIN bằng PUK).");
            return;
        }
        if (!ChipStatus.ACTIVE.equals(c.appletState)) {
            lose(State.CARD_INVALID, "Thẻ không còn ở trạng thái ACTIVE (" + c.appletState + "). PIN chưa được gửi.");
            return;
        }
        char[] o = pendingOld, n = pendingNew;
        pendingOld = null;
        pendingNew = null;
        state = State.SENDING;
        posts++;
        changed();
        repo.changePin(target.sessionId, o, n, this::onResult); // repository ghi đè o, n
    }

    private void onResult(Result<PinChange> r) {
        if (state != State.SENDING) return;
        if (r.isOk() && r.data != null) {
            result = r.data;
            if (r.data.pinTriesLeft >= 0) triesLeft = r.data.pinTriesLeft;
            state = State.SUCCEEDED;
            message = null;
            changed();
            return;
        }
        lastError = r;
        if (r.triesLeft >= 0) triesLeft = r.triesLeft;
        String code = r.code == null ? "" : r.code;
        switch (code) {
            case "VALIDATION_FAILED": {
                Map<String, String> e = new LinkedHashMap<>();
                for (Map.Entry<String, String> f : r.fieldErrors.entrySet()) {
                    if (F_OLD.equals(f.getKey()) || F_NEW.equals(f.getKey())) e.put(f.getKey(), f.getValue());
                }
                fieldErrors = e;
                finish(State.REJECTED, "Backend từ chối dữ liệu PIN. PIN không đổi.");
                return;
            }
            case "CARD_PIN_INCORRECT":
                if (triesLeft == 0) finish(State.BLOCKED, "PIN hiện tại không đúng. Thẻ đã bị khoá PIN — cần PUK.");
                else finish(State.WRONG_PIN, "PIN hiện tại không đúng." + (triesLeft > 0 ? " Còn " + triesLeft + " lần thử." : "")
                        + " PIN không đổi.");
                return;
            case "CARD_PIN_BLOCKED":
                triesLeft = 0;
                finish(State.BLOCKED, "PIN đã bị khoá. Cần mở khoá bằng PUK (Đầu đọc → Mở khoá PIN bằng PUK). Không tự mở khoá.");
                return;
            case "CARD_NOT_REGISTERED": case "CARD_NOT_ACTIVE": case "CARD_NOT_ISSUED": case "CARD_DESTROYED":
                finish(State.CARD_INVALID, r.message);
                return;
            case "CARD_PIN_NOT_VERIFIED":
                finish(State.REJECTED, "Thẻ báo chưa xác thực PIN nên không đổi. PIN không đổi — có thể thử lại.");
                return;
            case "CARD_COMMAND_REJECTED":
                finish(State.REJECTED, "Thẻ từ chối lệnh đổi PIN (" + r.message + "). PIN không đổi.");
                return;
            case "CARD_READER_BUSY":
                finish(State.REJECTED, r.message + " PIN chưa được gửi.");
                return;
            case "CARD_SESSION_NOT_FOUND":
                lose(State.SESSION_LOST, "Phiên làm việc với thẻ đã hết hạn hoặc đã đóng. PIN chưa đổi. Cắm lại thẻ.");
                invalid(r);
                return;
            case "CARD_MISMATCH":
                lose(State.CARD_CHANGED, "Thẻ trong đầu đọc đã thay đổi. Phiên đã đóng, PIN chưa đổi. Dừng thao tác.");
                invalid(r);
                return;
            case "CARD_NOT_PRESENT": case "CARD_READER_UNAVAILABLE": case "CARD_TIMEOUT": case "CARD_COMMUNICATION_FAILED":
                lose(State.SESSION_LOST, "Mất kết nối với đầu đọc/thẻ trước khi đổi PIN (" + r.message + "). PIN chưa đổi. "
                        + "Kiểm tra đầu đọc rồi cắm lại thẻ.");
                invalid(r);
                return;
            case "CARD_PIN_CHANGE_UNKNOWN":
                lose(State.UNKNOWN, "Chưa thể xác định PIN đã đổi hay chưa (đã gửi lệnh nhưng không nhận được phản hồi từ thẻ). "
                        + "Phiên đã đóng. KHÔNG thử lại PIN cũ hoặc PIN mới — báo thủ thư phụ trách xử lý.");
                invalid(r);
                return;
            default:
                break;
        }
        if (Result.NETWORK.equals(code) || Result.BAD_RESPONSE.equals(code) || r.httpStatus >= 500) {
            // Không biết request đã tới thẻ chưa → không gửi lại.
            lose(State.UNKNOWN, "Không nhận được kết quả từ máy chủ (" + r.message + "). Chưa thể xác định PIN đã đổi hay chưa. "
                    + "KHÔNG thử lại tự động — rút thẻ và báo thủ thư phụ trách.");
            if (r.httpStatus >= 500) invalid(r);
            return;
        }
        finish(State.REJECTED, r.message);
    }

    private void finish(State s, @Nullable String m) {
        state = s;
        message = m;
        changed();
    }

    private void lose(State s, String m) {
        wipePending();
        finish(s, m);
    }

    private void invalid(Result<?> r) { if (listener != null) listener.onSessionInvalid(r); }

    private void wipePending() {
        if (pendingOld != null) Arrays.fill(pendingOld, '\0');
        if (pendingNew != null) Arrays.fill(pendingNew, '\0');
        pendingOld = null;
        pendingNew = null;
    }

    /** Rời màn hình/kết thúc: xoá PIN đang chờ (nếu đang kiểm phiên thì sẽ không gửi). */
    public void cancel() {
        boolean wasChecking = state == State.CHECKING;
        wipePending();
        if (wasChecking) state = State.REJECTED;
        listener = null;
    }

    /** Chỉ cho test: còn giữ PIN chờ gửi hay không. */
    boolean holdsPinForTest() { return pendingOld != null || pendingNew != null; }

    private void changed() { if (listener != null) listener.onChanged(); }
}
