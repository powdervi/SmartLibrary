package com.smartlibrary.app.viewmodel;

import androidx.annotation.Nullable;

import com.smartlibrary.app.model.ChipStatus;
import com.smartlibrary.app.model.IssuedCard;
import com.smartlibrary.app.model.OneTimeSecret;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.repository.CardIssueRepository;
import com.smartlibrary.app.repository.remote.RemoteCalls;

import java.security.SecureRandom;
import java.util.Arrays;
import java.util.UUID;

/**
 * MỘT lần phát hành thẻ cho một sinh viên (REST M2 v1.0 APPROVED §1.5, §2, §5). Thuần Java, test được.
 * <ul>
 *   <li>{@code idempotencyKey} (UUID) và PUK (8 chữ số, {@link SecureRandom}) sinh ĐÚNG MỘT LẦN khi tạo; không đổi
 *   trong suốt flow. PIN/PUK giữ trong RAM ({@code char[]}) để retry gửi đúng body cũ; xoá khi có kết quả cuối,
 *   khi huỷ hoặc khi đăng xuất. Không log, không lưu bền.</li>
 *   <li>Chỉ gửi khi thủ thư đã xác nhận lưu PUK. Không gửi đồng thời; không bao giờ tự gửi lại.</li>
 *   <li>Kết quả chưa xác định (mạng, 5xx không rõ, IN_PROGRESS, READER_BUSY, phản hồi hỏng) → {@link State#RETRY_SAME}:
 *   người dùng bấm gửi lại với CÙNG key + CÙNG body (Backend replay theo journal).</li>
 *   <li>502 {@code CARD_OPERATION_UNKNOWN} → {@link State#UNKNOWN}: khoá phát hành lại, giữ {@code operationId}, chỉ
 *   còn đối soát. Reconcile {@code CARD_MISMATCH} (BLANK/thẻ khác) → vẫn UNKNOWN.</li>
 *   <li>Lỗi chắc chắn chưa ghi thẻ → {@link State#FAILED}: lần sau là flow MỚI (key mới, PUK mới, xác nhận lại).</li>
 *   <li>Mất bí mật khi chưa có kết quả (đăng xuất, app bị đóng) → {@link State#UNVERIFIED}: không gửi ISSUE mới cho tới
 *   khi xác minh bằng GET_STATUS hoặc thủ thư chủ động bỏ khoá sau khi đọc thấy thẻ vẫn BLANK.</li>
 * </ul>
 */
public final class IssueFlow {
    public enum State { READY, SENDING, RETRY_SAME, SUCCEEDED, FAILED, UNKNOWN, RECONCILING, UNVERIFIED }

    public interface Listener { void onChanged(IssueFlow flow); }

    public static final String CARD_OPERATION_UNKNOWN = "CARD_OPERATION_UNKNOWN";
    public static final String CARD_OPERATION_FAILED = "CARD_OPERATION_FAILED";
    public static final String CARD_MISMATCH = "CARD_MISMATCH";

    public final long studentId;
    public final String idempotencyKey;
    /** Phiên dùng cho ISSUE. Chỉ đổi được bằng {@link #rebindSession} khi chưa từng gửi (READY). */
    @Nullable private String sessionId;
    @Nullable public final String expiresOn;

    private final PendingIssueStore store;
    @Nullable private char[] pin;
    @Nullable private char[] puk;
    private boolean pukAcknowledged;
    private State state;
    private int sends;
    private long operationId = -1;
    @Nullable private IssuedCard issued;
    @Nullable private Result<?> lastError;
    @Nullable private String observedState;
    @Nullable private ChipStatus checkedStatus;
    @Nullable private Listener listener;

    /** Flow mới: nhận quyền sở hữu PIN của {@code cmd} (cmd bị xoá), sinh key + PUK. */
    IssueFlow(IssueCardDraft.Command cmd, PendingIssueStore store, SecureRandom random) {
        this.studentId = cmd.studentId;
        this.sessionId = cmd.sessionId;
        this.expiresOn = cmd.expiresOn;
        this.store = store;
        char[] p = cmd.pin();
        this.pin = p == null ? null : p.clone();
        cmd.wipe();
        this.puk = generatePuk(random);
        this.idempotencyKey = new UUID(random.nextLong(), random.nextLong()).toString();
        this.state = State.READY;
    }

    /** Khôi phục từ dấu vết lưu bền (không có bí mật): UNKNOWN nếu đã biết operationId, ngược lại UNVERIFIED. */
    IssueFlow(PendingIssueStore.Entry e, PendingIssueStore store) {
        this.studentId = e.studentId;
        this.idempotencyKey = e.idempotencyKey;
        this.sessionId = null;
        this.expiresOn = null;
        this.store = store;
        this.operationId = e.operationId;
        this.state = e.operationId > 0 ? State.UNKNOWN : State.UNVERIFIED;
    }

    /** PUK 8 chữ số bằng SecureRandom (M2-D2). */
    static char[] generatePuk(SecureRandom r) {
        char[] out = new char[8];
        for (int i = 0; i < out.length; i++) out[i] = (char) ('0' + r.nextInt(10));
        return out;
    }

    public void setListener(@Nullable Listener l) { listener = l; }

    private void changed() { if (listener != null) listener.onChanged(this); }

    public State state() { return state; }

    public int sends() { return sends; }

    public long operationId() { return operationId; }

    @Nullable public IssuedCard issued() { return issued; }

    @Nullable public Result<?> lastError() { return lastError; }

    /** {@code details.observedState} của reconcile CARD_MISMATCH gần nhất. */
    @Nullable public String observedState() { return observedState; }

    public boolean isPukAcknowledged() { return pukAcknowledged; }

    public boolean hasSecrets() { return pin != null && puk != null; }

    /** Đã từng gửi ISSUE (dữ liệu bị khoá, không sửa PIN/hạn thẻ được nữa). */
    public boolean wasSent() { return sends > 0; }

    /** Kết quả cuối: không còn gì để làm trên flow này. */
    public boolean isFinal() { return state == State.SUCCEEDED || state == State.FAILED; }

    /** Flow đang chặn phát hành mới cho sinh viên này (đã gửi mà chưa có kết quả cuối). */
    public boolean blocksNewIssue() {
        return state == State.SENDING || state == State.RETRY_SAME || state == State.UNKNOWN
                || state == State.RECONCILING || state == State.UNVERIFIED;
    }

    public boolean isBusy() { return state == State.SENDING || state == State.RECONCILING; }

    /** Bản sao PUK để hiển thị cho thủ thư (chỉ trước khi xác nhận đã lưu). Người nhận phải wipe. */
    @Nullable
    public OneTimeSecret pukForDisplay() {
        if (puk == null || pukAcknowledged || state != State.READY) return null;
        return new OneTimeSecret(puk);
    }

    /** Thủ thư xác nhận đã lưu PUK → cho phép gửi. */
    public void acknowledgePuk() {
        if (state != State.READY || puk == null) return;
        pukAcknowledged = true;
        changed();
    }

    @Nullable public String sessionId() { return sessionId; }

    /**
     * BL-3: phiên cũ hết hạn trước khi gửi → gắn phiên mới (đã kiểm BLANK). Chỉ khi READY và CHƯA từng gửi: key chưa
     * dùng nên giữ nguyên key + PUK thủ thư đã lưu. Sau lần gửi đầu, body (kể cả sessionId) cố định cho mọi lần gửi lại
     * (Contract M2 §1.5: Backend replay theo key trước khi kiểm phiên).
     */
    public boolean rebindSession(@Nullable String newSessionId) {
        if (newSessionId == null || state != State.READY || sends > 0) return false;
        sessionId = newSessionId;
        return true;
    }

    public boolean canSend() {
        if (!hasSecrets() || sessionId == null || expiresOn == null) return false;
        return (state == State.READY && pukAcknowledged) || state == State.RETRY_SAME;
    }

    /**
     * Gửi (hoặc gửi lại khi {@link State#RETRY_SAME}) đúng một request với CÙNG key + CÙNG body.
     * @return false nếu không được gửi lúc này.
     */
    public boolean send(CardIssueRepository repo) {
        if (!canSend()) return false;
        state = State.SENDING;
        sends++;
        lastError = null;
        store.put(new PendingIssueStore.Entry(studentId, idempotencyKey, operationId));
        changed();
        repo.issue(idempotencyKey, sessionId, studentId, pin, puk, expiresOn, this::onIssue);
        return true;
    }

    void onIssue(Result<IssuedCard> r) {
        if (state != State.SENDING) return;
        if (r.isOk() && r.data != null) {
            succeed(r.data);
            return;
        }
        long op = RemoteCalls.longDetail(r.details, "operationId");
        if (op > 0) operationId = op;
        lastError = r;
        String code = r.code == null ? "" : r.code;
        if (CARD_OPERATION_UNKNOWN.equals(code)) {
            wipeSecrets0();
            // Contract luôn kèm details.operationId; thiếu → không đối soát được theo id → UNVERIFIED (vẫn khoá).
            state = operationId > 0 ? State.UNKNOWN : State.UNVERIFIED;
            store.put(new PendingIssueStore.Entry(studentId, idempotencyKey, operationId));
        } else if (isUncertain(r)) {
            state = hasSecrets() ? State.RETRY_SAME : State.UNVERIFIED;
            store.put(new PendingIssueStore.Entry(studentId, idempotencyKey, operationId));
        } else {
            fail();
        }
        changed();
    }

    /**
     * Kết quả mà gửi lại cùng key là cách đúng để biết kết quả (journal Backend trả replay/422/502).
     * Mọi mã khác theo contract §1.4 là "chắc chắn không áp dụng lên thẻ".
     */
    static boolean isUncertain(Result<?> r) {
        String code = r.code == null ? "" : r.code;
        switch (code) {
            case Result.NETWORK:
            case Result.BAD_RESPONSE:
            case "CARD_OPERATION_IN_PROGRESS":
            case "CARD_READER_BUSY":
            case "DATA_CONFLICT":
                return true;
            case "CARD_COMMAND_REJECTED":
            case "CARD_COMMUNICATION_FAILED":
            case "CARD_TIMEOUT":
            case "CARD_READER_UNAVAILABLE":
                return false; // §1.4: thẻ chưa nhận ISSUE (NOT_SENT) hoặc từ chối (REJECTED)
            default:
                return r.httpStatus >= 500; // lỗi máy chủ không rõ: gửi lại cùng key để đọc journal
        }
    }

    private void succeed(IssuedCard c) {
        issued = c;
        operationId = c.operationId;
        wipeSecrets0();
        state = State.SUCCEEDED;
        store.remove(studentId);
        changed();
    }

    private void fail() {
        wipeSecrets0();
        state = State.FAILED;
        store.remove(studentId);
    }

    /** Huỷ trước khi gửi: xoá bí mật. Không có tác dụng khi đã gửi (phải có kết quả cuối hoặc đối soát). */
    public boolean cancel() {
        if (state != State.READY) return false;
        fail();
        changed();
        return true;
    }

    /** Đối soát operation UNKNOWN bằng GET_STATUS qua phiên mới trên CÙNG thẻ (§2). Không gửi lệnh ghi. */
    public boolean reconcile(CardIssueRepository repo, @Nullable String newSessionId) {
        if (state != State.UNKNOWN || operationId <= 0 || newSessionId == null) return false;
        state = State.RECONCILING;
        lastError = null;
        changed();
        repo.reconcile(operationId, newSessionId, r -> {
            if (state != State.RECONCILING) return;
            if (r.isOk() && r.data != null) {
                observedState = null;
                succeed(r.data);
                return;
            }
            lastError = r;
            if (CARD_OPERATION_FAILED.equals(r.code)) {
                fail(); // journal: chắc chắn không áp dụng → được phát hành lại bằng flow mới
            } else {
                // CARD_MISMATCH (BLANK / thẻ khác), lỗi phiên, mạng…: vẫn UNKNOWN, không phát hành lại (M2-D10)
                observedState = CARD_MISMATCH.equals(r.code) ? RemoteCalls.stringDetail(r.details, "observedState") : null;
                state = State.UNKNOWN;
            }
            changed();
        });
        return true;
    }

    /**
     * UNVERIFIED (không biết operationId): đối chiếu GET_STATUS của thẻ trong đầu đọc. Thẻ không BLANK và Backend
     * gắn đúng sinh viên này → đã phát hành (xoá dấu vết). Thẻ BLANK → ghi nhận để thủ thư có thể bỏ khoá.
     * @return true nếu xác minh được thẻ đã phát hành.
     */
    public boolean checkWithStatus(@Nullable ChipStatus s) {
        if (state != State.UNVERIFIED || s == null) return false;
        checkedStatus = s;
        if (!s.isBlank() && s.studentId != null && s.studentId == studentId && s.cardId != null) {
            state = State.SUCCEEDED;
            store.remove(studentId);
            changed();
            return true;
        }
        changed();
        return false;
    }

    /** Thủ thư bỏ khoá cục bộ — chỉ sau khi đã đọc thấy thẻ BLANK ở {@link #checkWithStatus}. Backend vẫn chặn
     * (STUDENT_ALREADY_HAS_CARD) nếu operation cũ còn giữ suất của sinh viên. */
    public boolean canReleaseAfterBlankCheck() {
        return state == State.UNVERIFIED && checkedStatus != null && checkedStatus.isBlank();
    }

    public boolean releaseAfterBlankCheck() {
        if (!canReleaseAfterBlankCheck()) return false;
        state = State.FAILED;
        store.remove(studentId);
        changed();
        return true;
    }

    /** Đăng xuất / hết phiên đăng nhập: xoá PIN/PUK. Đang chờ kết quả → UNVERIFIED (giữ dấu vết). */
    void wipeSecrets() {
        boolean had = hasSecrets();
        wipeSecrets0();
        if (!had) return;
        if (state == State.READY) state = State.FAILED;
        else if (state == State.RETRY_SAME) state = State.UNVERIFIED;
        // SENDING: callback trễ sẽ quyết định (không còn bí mật → không thể RETRY_SAME)
        changed();
    }

    private void wipeSecrets0() {
        if (pin != null) Arrays.fill(pin, '\0');
        if (puk != null) Arrays.fill(puk, '\0');
        pin = null;
        puk = null;
    }

    @Override
    public String toString() { return "IssueFlow[student=" + studentId + ", state=" + state + ", pin=REDACTED, puk=REDACTED]"; }
}
