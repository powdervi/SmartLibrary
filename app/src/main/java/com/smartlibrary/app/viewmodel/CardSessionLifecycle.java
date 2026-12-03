package com.smartlibrary.app.viewmodel;

import androidx.annotation.Nullable;

import com.smartlibrary.app.model.CardSession;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.repository.CardSessionRepository;

/**
 * Vòng đời một Card Session trên Backend (Java thuần, không phụ thuộc Android → unit test được).
 *
 * <ul>
 *   <li>Tối đa MỘT phiên và MỘT request tới đầu đọc tại một thời điểm (không chiếm reader ngoài ý muốn).</li>
 *   <li>Không polling, không retry tự động; người dùng chủ động "Đọc lại trạng thái".</li>
 *   <li>Rút thẻ khi POST đang chạy: phiên trả về muộn bị DELETE ngay.</li>
 *   <li>Lỗi làm Backend huỷ phiên (404 hết hạn, 409 đổi thẻ, 5xx thẻ, 401/403) → bỏ phiên cục bộ.
 *       Mất mạng / 409 bận → giữ phiên, báo người dùng.</li>
 * </ul>
 */
public final class CardSessionLifecycle {
    public enum Phase { IDLE, OPENING, CONNECTED, CLOSING, CLOSED, FAILED }

    public interface Listener {
        void onChanged();

        /** Thông báo không làm đổi trạng thái (ví dụ đọc lại thất bại do mất mạng). */
        void onNotice(String message);
    }

    private static final Listener NONE = new Listener() {
        @Override public void onChanged() {}

        @Override public void onNotice(String message) {}
    };

    private final CardSessionRepository repo;
    private Listener listener = NONE;
    private Phase phase = Phase.IDLE;
    @Nullable private CardSession session;
    @Nullable private String readerName;
    @Nullable private String errorCode;
    @Nullable private String errorMessage;
    private boolean refreshing;
    /** Tăng mỗi khi bắt đầu/huỷ một thao tác; callback cũ so sánh để tự bỏ qua. */
    private int generation;

    public CardSessionLifecycle(CardSessionRepository repo) { this.repo = repo; }

    public void setListener(@Nullable Listener l) { listener = l == null ? NONE : l; }

    public Phase phase() { return phase; }

    @Nullable public CardSession session() { return phase == Phase.CONNECTED ? session : null; }

    @Nullable public String readerName() { return readerName; }

    @Nullable public String errorCode() { return errorCode; }

    @Nullable public String errorMessage() { return errorMessage; }

    public boolean isRefreshing() { return refreshing; }

    /** Đang giữ (hoặc đang xin) phiên trên Backend. */
    public boolean holdsReader() { return phase == Phase.OPENING || phase == Phase.CONNECTED || phase == Phase.CLOSING; }

    /** Cắm thẻ = POST /card-sessions. Trả false nếu đang có phiên/thao tác khác. */
    public boolean open(@Nullable String reader) {
        if (holdsReader()) return false;
        final int my = ++generation;
        readerName = reader;
        session = null;
        errorCode = null;
        errorMessage = null;
        refreshing = false;
        phase = Phase.OPENING;
        listener.onChanged();
        repo.open(reader, r -> {
            if (my != generation) {
                // Người dùng đã rút thẻ/thoát trong lúc chờ: không để phiên mồ côi giữ đầu đọc.
                if (r.isOk() && r.data != null) repo.close(r.data.sessionId, ignored -> {});
                return;
            }
            if (r.isOk()) {
                session = r.data;
                readerName = r.data.readerName;
                phase = Phase.CONNECTED;
            } else {
                fail(r);
            }
            listener.onChanged();
        });
        return true;
    }

    /** Kết quả một lần GET status do người gọi yêu cầu (gọi SAU khi trạng thái phiên đã cập nhật). */
    public interface Done {
        void done(Result<?> r);
    }

    /** GET status trên phiên hiện tại; bỏ qua nếu đang có request khác. */
    public boolean refresh() { return refresh(null); }

    /**
     * GET status; {@code cb} nhận kết quả sau khi phiên đã cập nhật và TRƯỚC {@link Listener#onChanged()} để người
     * gọi kịp ghi nhận phán quyết trước khi UI vẽ lại. Phiên bị huỷ/đổi giữa chừng → không gọi {@code cb}.
     * @return false nếu không gửi request (không CONNECTED hoặc đang có request khác).
     */
    public boolean refresh(@Nullable Done cb) {
        if (phase != Phase.CONNECTED || session == null || refreshing) return false;
        final int my = generation;
        final CardSession current = session;
        refreshing = true;
        listener.onChanged();
        repo.status(current.sessionId, r -> {
            if (my != generation) return;
            refreshing = false;
            if (r.isOk()) {
                session = current.withStatus(r.data);
            } else if (invalidatesSession(r)) {
                session = null;
                fail(r);
            } else {
                listener.onNotice(r.message);
            }
            if (cb != null) cb.done(r);
            listener.onChanged();
        });
        return true;
    }

    /** Rút thẻ = DELETE phiên (nếu có). Luôn kết thúc ở CLOSED. */
    public void close() {
        final int my = ++generation;
        refreshing = false;
        CardSession s = session;
        session = null;
        if (s == null) {
            // OPENING: callback POST sẽ thấy generation đổi và tự DELETE phiên trả về.
            phase = Phase.CLOSED;
            listener.onChanged();
            return;
        }
        phase = Phase.CLOSING;
        listener.onChanged();
        repo.close(s.sessionId, r -> {
            if (my != generation) return;
            phase = Phase.CLOSED;
            if (!r.isOk() && !"CARD_SESSION_NOT_FOUND".equals(r.code)) {
                listener.onNotice("Chưa xác nhận được việc đóng phiên (" + r.message
                        + "). Backend tự đóng phiên sau 2 phút không dùng.");
            }
            listener.onChanged();
        });
    }

    /**
     * Thoát hẳn (đăng xuất, huỷ Activity): DELETE best-effort, không chờ kết quả, về IDLE.
     */
    public void release() {
        CardSession s = session;
        ++generation;
        session = null;
        refreshing = false;
        phase = Phase.IDLE;
        errorCode = null;
        errorMessage = null;
        if (s != null) repo.close(s.sessionId, ignored -> {});
    }

    /**
     * Một request khác trên phiên (VERIFY_PIN/GET_INFO) báo phiên không còn dùng được: chuyển FAILED với lỗi đó
     * và DELETE best-effort (Backend có thể vẫn giữ phiên khi lỗi là 502 CARD_COMMAND_REJECTED/RESPONSE_INVALID;
     * nếu phiên đã mất, DELETE trả 404 và bị bỏ qua). Không gửi lại request gây lỗi.
     */
    public void abandon(Result<?> r) {
        CardSession s = session;
        ++generation;
        session = null;
        refreshing = false;
        fail(r);
        listener.onChanged();
        if (s != null) repo.close(s.sessionId, ignored -> {});
    }

    /** Credentials đã mất (401 toàn cục): không gọi được DELETE, chỉ bỏ cục bộ (Backend hết hạn sau 2 phút). */
    public void dropLocal() {
        ++generation;
        session = null;
        refreshing = false;
        phase = Phase.IDLE;
        errorCode = null;
        errorMessage = null;
    }

    /** Về trạng thái chờ sau CLOSED/FAILED (không đụng Backend). */
    public void acknowledge() {
        if (holdsReader()) return;
        phase = Phase.IDLE;
        errorCode = null;
        errorMessage = null;
        listener.onChanged();
    }

    private void fail(Result<?> r) {
        phase = Phase.FAILED;
        errorCode = r.code;
        errorMessage = r.message;
    }

    /** Lỗi khiến phiên trên Backend không còn dùng được. */
    static boolean invalidatesSession(Result<?> r) {
        if (Result.NETWORK.equals(r.code) || "CARD_READER_BUSY".equals(r.code)) return false;
        if ("CARD_SESSION_NOT_FOUND".equals(r.code) || "CARD_MISMATCH".equals(r.code)) return true;
        return r.httpStatus == 401 || r.httpStatus == 403 || r.httpStatus >= 500;
    }
}
