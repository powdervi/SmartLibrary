package com.smartlibrary.app.viewmodel;

import androidx.annotation.Nullable;

import com.smartlibrary.app.model.CardSession;
import com.smartlibrary.app.model.ChipStatus;
import com.smartlibrary.app.model.Result;

/**
 * BL-3 (M2B.5): kiểm tra Card Session ở bước Xác nhận phát hành, trước khi cho phép ISSUE_CARD.
 * Java thuần (không phụ thuộc Android) → unit test được.
 *
 * <ul>
 *   <li>{@link #check()} = đúng MỘT {@code GET /card-sessions/{id}/status} qua {@link CardSessionLifecycle} (không
 *       polling). Request thành công cũng làm mới idle 2 phút của Backend.</li>
 *   <li>ISSUE chỉ được phép trên ĐÚNG phiên vừa kiểm thấy BLANK, cùng đầu đọc đã chọn, và kết quả kiểm còn mới
 *       ({@link #FRESH_MS}).</li>
 *   <li>Phiên hết hạn (404 {@code CARD_SESSION_NOT_FOUND}) → không bao giờ gửi trên sessionId cũ; người dùng mở phiên
 *       mới, kiểm lại BLANK, rồi tự bấm phát hành. Gate không bao giờ tự gửi ISSUE.</li>
 *   <li>{@link #autoCheck()} tự kiểm tối đa một lần cho mỗi sessionId, an toàn khi UI vẽ lại liên tục
 *       (tránh lặp kiểu BUG-2).</li>
 * </ul>
 */
public final class IssueSessionGate {
    public enum State {
        /** Chưa kiểm phiên hiện tại (hoặc kết quả kiểm đã cũ). */
        UNCHECKED,
        /** Đang GET status. */
        CHECKING,
        /** Phiên hợp lệ, thẻ BLANK, kết quả còn mới → được phép phát hành. */
        BLANK_OK,
        /** Không còn phiên (hết hạn/đã đóng/lỗi phiên) → cần mở phiên mới. */
        EXPIRED,
        /** Đang mở phiên mới. */
        RECONNECTING,
        /** Đầu đọc bận (409 CARD_READER_BUSY khi mở phiên). */
        READER_BUSY,
        /** Phiên hiện tại ở đầu đọc khác với đầu đọc đã chọn. */
        WRONG_READER,
        /** Thẻ trong đầu đọc không còn BLANK → dừng. */
        NOT_BLANK,
        /** Không kiểm được (mất mạng, bận, lỗi tạm) → phiên vẫn giữ, có thể kiểm lại. */
        UNAVAILABLE
    }

    public interface Clock {
        long now();
    }

    public interface Listener {
        void onChanged();
    }

    /** Kết quả BLANK chỉ dùng được trong khoảng này (idle Backend = 2 phút). */
    public static final long FRESH_MS = 60_000L;

    private final CardSessionLifecycle life;
    private final Clock clock;
    @Nullable private final String expectedReader;
    @Nullable private Listener listener;

    /** sessionId đang được GET status; null = không kiểm. Phiên bị thay/huỷ giữa chừng → coi như hết kiểm. */
    @Nullable private String checkingSessionId;
    @Nullable private String verdictSessionId;
    @Nullable private State verdict;
    private long checkedAt;
    @Nullable private Result<?> lastError;
    @Nullable private String observedState;
    @Nullable private String autoCheckedSessionId;

    /** @param expectedReader đầu đọc thủ thư đã chọn khi bắt đầu phát hành (null = không ràng buộc). */
    public IssueSessionGate(CardSessionLifecycle life, @Nullable String expectedReader, Clock clock) {
        this.life = life;
        this.expectedReader = expectedReader;
        this.clock = clock;
    }

    public void setListener(@Nullable Listener l) { listener = l; }

    @Nullable public String expectedReader() { return expectedReader; }

    @Nullable public Result<?> lastError() { return lastError; }

    @Nullable public String observedState() { return observedState; }

    public long checkedAt() { return checkedAt; }

    /** Trạng thái hiện tại, suy ra từ phiên đang có + phán quyết gần nhất cho đúng phiên đó. */
    public State state() {
        if (isChecking()) return State.CHECKING;
        CardSession s = life.session();
        if (s == null) {
            if (life.phase() == CardSessionLifecycle.Phase.OPENING) return State.RECONNECTING;
            if (life.phase() == CardSessionLifecycle.Phase.FAILED && "CARD_READER_BUSY".equals(life.errorCode())) {
                return State.READER_BUSY;
            }
            return State.EXPIRED;
        }
        if (expectedReader != null && !expectedReader.equals(s.readerName)) return State.WRONG_READER;
        if (verdict == null || !s.sessionId.equals(verdictSessionId)) return State.UNCHECKED;
        if (verdict == State.BLANK_OK && clock.now() - checkedAt >= FRESH_MS) return State.UNCHECKED;
        return verdict;
    }

    private boolean isChecking() {
        if (checkingSessionId == null) return false;
        CardSession s = life.session();
        if (s != null && checkingSessionId.equals(s.sessionId) && life.isRefreshing()) return true;
        checkingSessionId = null; // phiên đã đổi/huỷ: callback cũ bị lifecycle bỏ qua, không chờ nữa
        return false;
    }

    /** Mã lỗi khiến phiên mất (vd. CARD_SESSION_NOT_FOUND) — để hiển thị lý do. */
    @Nullable public String sessionErrorCode() { return life.session() == null ? life.errorCode() : null; }

    /** sessionId đã được kiểm BLANK và còn hợp lệ; null nếu chưa được phép phát hành. */
    @Nullable public String verifiedSessionId() { return state() == State.BLANK_OK ? verdictSessionId : null; }

    public boolean allowsIssue() { return verifiedSessionId() != null; }

    /** Tự kiểm khi vào/vẽ lại bước Xác nhận: tối đa một lần cho mỗi sessionId. */
    public boolean autoCheck() {
        CardSession s = life.session();
        if (s == null || s.sessionId.equals(autoCheckedSessionId)) return false;
        autoCheckedSessionId = s.sessionId;
        return check();
    }

    /** Một GET status trên phiên hiện tại (người dùng bấm "Kiểm tra" hoặc {@link #autoCheck()}). */
    public boolean check() {
        if (isChecking()) return false;
        CardSession s = life.session();
        if (s == null) { changed(); return false; }
        if (expectedReader != null && !expectedReader.equals(s.readerName)) { changed(); return false; }
        final String sid = s.sessionId;
        checkingSessionId = sid;
        lastError = null;
        boolean started = life.refresh(r -> onChecked(sid, r));
        if (!started) {
            // Lifecycle đang có request khác: không gửi chồng; coi như chưa kiểm được.
            checkingSessionId = null;
            record(sid, State.UNAVAILABLE);
            lastError = Result.fail("CARD_SESSION_BUSY", "Đầu đọc đang xử lý yêu cầu khác. Thử kiểm tra lại.");
        }
        changed();
        return started;
    }

    private void onChecked(String sid, Result<?> r) {
        checkingSessionId = null;
        CardSession cs = life.session();
        if (!r.isOk()) {
            lastError = r;
            // Phiên bị huỷ (404/MISMATCH/5xx…) → lifecycle đã bỏ phiên → state() = EXPIRED.
            if (cs != null && sid.equals(cs.sessionId)) record(sid, State.UNAVAILABLE);
        } else if (cs == null || !sid.equals(cs.sessionId)) {
            verdict = null; // phiên đổi giữa chừng → phải kiểm lại phiên mới
        } else {
            ChipStatus st = cs.status;
            observedState = st == null ? null : st.appletState;
            if (st != null && ChipStatus.BLANK.equals(st.appletState)) {
                record(sid, State.BLANK_OK);
                checkedAt = clock.now();
            } else {
                record(sid, State.NOT_BLANK);
            }
        }
        changed();
    }

    private void record(String sid, State v) {
        verdictSessionId = sid;
        verdict = v;
    }

    /**
     * Chuẩn bị gửi: chỉ khi được phép; flow READY chưa gửi lần nào được gắn sang phiên vừa kiểm (giữ key + PUK).
     * @return true nếu flow sẵn sàng gửi trên đúng phiên đã kiểm BLANK.
     */
    public boolean prepare(IssueFlow f) {
        String sid = verifiedSessionId();
        if (sid == null || f == null) return false;
        if (sid.equals(f.sessionId())) return true;
        return f.rebindSession(sid);
    }

    private void changed() { if (listener != null) listener.onChanged(); }
}
