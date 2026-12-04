package com.smartlibrary.app.viewmodel;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.smartlibrary.app.model.CardSession;
import com.smartlibrary.app.model.ChipStatus;
import com.smartlibrary.app.model.PinChange;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.repository.CardPinChangeRepository;
import com.smartlibrary.app.repository.RepoCallback;
import com.smartlibrary.app.viewmodel.ChangePinFlow.State;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * M3-PIN — unit test thuần cho Đổi PIN (repository giả, callback do test điều khiển). Không có request thật, không thẻ.
 * PIN trong test là giá trị giả lập, không phải PIN của thẻ demo.
 */
public class ChangePinFlowTest {
    private static final String READER = "JAVACOS Virtual Contact Reader 0";
    private static final String SID = "11111111-1111-4111-8111-111111111111";
    private static final String SID2 = "22222222-2222-4222-8222-222222222222";
    private static final String UID = "0A0B0C0D0E0F1011";

    /** Repository change-pin giả: ghi lại lần gọi + bản sao PIN nhận được (để kiểm repository nhận đúng). */
    static final class FakePinChange implements CardPinChangeRepository {
        final List<RepoCallback<PinChange>> pending = new ArrayList<>();
        final List<String> sessions = new ArrayList<>();
        final List<String> received = new ArrayList<>();
        final List<char[]> arrays = new ArrayList<>();

        @Override
        public void changePin(String sessionId, char[] oldPin, char[] newPin, RepoCallback<PinChange> cb) {
            sessions.add(sessionId);
            received.add(new String(oldPin) + ">" + new String(newPin));
            arrays.add(oldPin);
            arrays.add(newPin);
            java.util.Arrays.fill(oldPin, '\0'); // như repository thật
            java.util.Arrays.fill(newPin, '\0');
            pending.add(cb);
        }

        void answer(Result<PinChange> r) { pending.get(pending.size() - 1).onResult(r); }
    }

    private CardSessionLifecycleTest.FakeRepo sessions;
    private CardSessionLifecycle life;
    private FakePinChange pins;
    private final List<Result<?>> invalidated = new ArrayList<>();
    private int renders;

    private static ChipStatus chip(String uid, String state, int tries, Long cardId) {
        return new ChipStatus(uid, state, tries, 5, "2026-12-04T09:00:00Z", cardId, 6L);
    }

    private static <T> Result<T> http(int status, String code) { return Result.httpFail(status, code, code, null); }

    private static <T> Result<T> httpTries(int status, String code, int tries) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("pinTriesLeft", (double) tries);
        return Result.httpFail(status, code, code, null, tries, d);
    }

    private static PinChange ok() { return new PinChange(UID, 7L, "ACTIVE", 3, true, "2026-12-04T09:01:00Z"); }

    @Before
    public void setUp() {
        sessions = new CardSessionLifecycleTest.FakeRepo();
        life = new CardSessionLifecycle(sessions);
        pins = new FakePinChange();
    }

    private void connect(String sid, ChipStatus c) {
        assertTrue(life.open(READER));
        sessions.opens.get(sessions.opens.size() - 1).onResult(Result.ok(new CardSession(sid, READER, "CONNECTED", null, c)));
    }

    private ChangePinFlow flow() {
        ChangePinFlow f = new ChangePinFlow(life, pins);
        f.setListener(new ChangePinFlow.Listener() {
            @Override public void onChanged() { renders++; }

            @Override public void onSessionInvalid(Result<?> r) { invalidated.add(r); life.abandon(r); }
        });
        return f;
    }

    private ChangePinFlow editing() {
        connect(SID, chip(UID, ChipStatus.ACTIVE, 3, 7L));
        ChangePinFlow f = flow();
        assertEquals(State.EDITING, f.state());
        return f;
    }

    private boolean submit(ChangePinFlow f, String o, String n, String c) {
        return f.submit(o.toCharArray(), n.toCharArray(), c.toCharArray());
    }

    private int gets() {
        int n = 0;
        for (String c : sessions.calls) if (c.startsWith("GET ")) n++;
        return n;
    }

    private void answerStatus(ChipStatus c) { sessions.statuses.get(sessions.statuses.size() - 1).onResult(Result.ok(c)); }

    /** Xác nhận hợp lệ + GET kiểm phiên trả đúng thẻ → POST. */
    private void submitAndPassCheck(ChangePinFlow f) {
        assertTrue(submit(f, "1357", "8642", "8642"));
        assertEquals(State.CHECKING, f.state());
        answerStatus(chip(UID, ChipStatus.ACTIVE, 3, 7L));
        assertEquals(State.SENDING, f.state());
    }

    // 1. Form hợp lệ → đúng 1 POST (sau 1 GET kiểm phiên)
    @Test
    public void validForm_checksSessionOnce_thenExactlyOnePost_onSameSession() {
        ChangePinFlow f = editing();
        submitAndPassCheck(f);
        assertEquals(1, gets());
        assertEquals(1, pins.pending.size());
        assertEquals(SID, pins.sessions.get(0));
        assertEquals("1357>8642", pins.received.get(0));
        assertEquals(1, f.posts());
        assertFalse(f.holdsPinForTest());
    }

    // 2–4. Lỗi định dạng / trùng / nhập lại sai → 0 request
    @Test
    public void invalidPins_noRequest() {
        ChangePinFlow f = editing();
        String[][] bad = {
                {"123", "4567", "4567"}, {"1234567", "4567", "4567"}, {"12a4", "4567", "4567"}, {"", "4567", "4567"},
                {"1234", "45", "45"}, {"1234", "45678901", "45678901"}, {"1234", "４５６７", "４５６７"}, {"1234", "45 7", "45 7"}};
        for (String[] b : bad) assertFalse(submit(f, b[0], b[1], b[2]));
        assertEquals(0, gets());
        assertTrue(pins.pending.isEmpty());
        assertEquals(State.EDITING, f.state());
    }

    @Test
    public void newEqualsOld_noRequest() {
        ChangePinFlow f = editing();
        assertFalse(submit(f, "2468", "2468", "2468"));
        assertEquals("PIN mới phải khác PIN hiện tại", f.fieldErrors().get(ChangePinFlow.F_NEW));
        assertEquals(0, gets());
        assertTrue(pins.pending.isEmpty());
    }

    @Test
    public void confirmMismatch_noRequest() {
        ChangePinFlow f = editing();
        assertFalse(submit(f, "1357", "8642", "8643"));
        assertEquals("Nhập lại PIN mới không khớp", f.fieldErrors().get(ChangePinFlow.F_CONFIRM));
        assertEquals(0, gets());
        assertTrue(pins.pending.isEmpty());
    }

    @Test
    public void callerArraysAlwaysWiped_validOrNot() {
        ChangePinFlow f = editing();
        char[] o = "1357".toCharArray(), n = "1357".toCharArray(), c = "1357".toCharArray();
        f.submit(o, n, c);
        for (char[] a : new char[][]{o, n, c}) for (char x : a) assertEquals('\0', x);
        char[] o2 = "1357".toCharArray(), n2 = "8642".toCharArray(), c2 = "8642".toCharArray();
        assertTrue(f.submit(o2, n2, c2));
        for (char[] a : new char[][]{o2, n2, c2}) for (char x : a) assertEquals('\0', x);
        assertTrue(f.holdsPinForTest()); // giữ bản riêng chỉ trong lúc kiểm phiên
        answerStatus(chip(UID, ChipStatus.ACTIVE, 3, 7L));
        assertFalse(f.holdsPinForTest());
        for (char[] a : pins.arrays) for (char x : a) assertEquals('\0', x);
    }

    // 5. 200 → thành công
    @Test
    public void ok200_succeeded_withCardIdAndActive() {
        ChangePinFlow f = editing();
        submitAndPassCheck(f);
        pins.answer(Result.ok(ok()));
        assertEquals(State.SUCCEEDED, f.state());
        assertEquals(Long.valueOf(7), f.result().cardId);
        assertEquals("ACTIVE", f.result().appletState);
        assertTrue(f.result().pinVerified);
        assertEquals(3, f.triesLeft());
        assertFalse(f.canSubmit());
        assertFalse(submit(f, "8642", "1111", "1111"));
        assertEquals(1, pins.pending.size());
    }

    // 6. PIN cũ sai → số lượt còn lại từ Backend
    @Test
    public void wrongOldPin_showsTriesLeftFromBackend_manualRetryOnly() {
        ChangePinFlow f = editing();
        submitAndPassCheck(f);
        pins.answer(httpTries(422, "CARD_PIN_INCORRECT", 2));
        assertEquals(State.WRONG_PIN, f.state());
        assertEquals(2, f.triesLeft());
        assertTrue(f.message().contains("Còn 2 lần thử"));
        assertEquals(1, pins.pending.size()); // không tự gửi lại
        assertTrue(f.canSubmit());
        assertTrue(invalidated.isEmpty());
    }

    @Test
    public void wrongOldPin_lastTry_isBlocked() {
        ChangePinFlow f = editing();
        submitAndPassCheck(f);
        pins.answer(httpTries(422, "CARD_PIN_INCORRECT", 0));
        assertEquals(State.BLOCKED, f.state());
        assertFalse(f.canSubmit());
    }

    // 7. Phiên hết hạn → không gửi CHANGE_PIN
    @Test
    public void sessionExpiredAtCheck_404_noChangePin() {
        ChangePinFlow f = editing();
        assertTrue(submit(f, "1357", "8642", "8642"));
        sessions.statuses.get(0).onResult(http(404, "CARD_SESSION_NOT_FOUND"));
        assertEquals(State.SESSION_LOST, f.state());
        assertTrue(pins.pending.isEmpty());
        assertFalse(f.holdsPinForTest());
        assertFalse(f.canSubmit());
    }

    @Test
    public void sessionGoneBeforeConfirm_noRequestAtAll() {
        ChangePinFlow f = editing();
        life.close(); // Eject / phiên đóng trước khi bấm xác nhận
        assertFalse(submit(f, "1357", "8642", "8642"));
        assertEquals(State.SESSION_LOST, f.state());
        assertEquals(0, gets());
        assertTrue(pins.pending.isEmpty());
    }

    @Test
    public void reinsertedNewSession_oldFlowNeverSends_newFlowBindsNewSession() {
        ChangePinFlow old = editing();
        life.close();
        sessions.closes.get(0).onResult(Result.ok(null));
        life.acknowledge();
        connect(SID2, chip(UID, ChipStatus.ACTIVE, 3, 7L));
        assertFalse(submit(old, "1357", "8642", "8642")); // flow cũ gắn SID → không gửi trên phiên mới
        assertEquals(State.SESSION_LOST, old.state());
        ChangePinFlow fresh = flow();
        assertEquals(SID2, fresh.target().sessionId);
        assertTrue(submit(fresh, "1357", "8642", "8642"));
        answerStatus(chip(UID, ChipStatus.ACTIVE, 3, 7L));
        assertEquals(SID2, pins.sessions.get(0));
    }

    @Test
    public void sessionClosedWhileChecking_sync_abortsWithoutSending() {
        ChangePinFlow f = editing();
        assertTrue(submit(f, "1357", "8642", "8642"));
        life.close(); // generation đổi → callback GET cũ bị lifecycle bỏ qua
        f.sync();
        assertEquals(State.SESSION_LOST, f.state());
        assertFalse(f.holdsPinForTest());
        answerStatus(chip(UID, ChipStatus.ACTIVE, 3, 7L)); // trả muộn: bị bỏ qua
        assertTrue(pins.pending.isEmpty());
    }

    @Test
    public void networkAtCheck_keepsSession_noPost_manualRetry() {
        ChangePinFlow f = editing();
        assertTrue(submit(f, "1357", "8642", "8642"));
        sessions.statuses.get(0).onResult(Result.fail(Result.NETWORK, "offline"));
        assertEquals(State.REJECTED, f.state());
        assertTrue(f.canSubmit());
        assertTrue(pins.pending.isEmpty());
        assertFalse(f.holdsPinForTest());
    }

    // 8. CardID không khớp → chặn
    @Test
    public void differentCardAtCheck_blocked_noPost() {
        ChangePinFlow f = editing();
        assertTrue(submit(f, "1357", "8642", "8642"));
        answerStatus(chip("FFEEDDCCBBAA0099", ChipStatus.ACTIVE, 3, 8L));
        assertEquals(State.CARD_CHANGED, f.state());
        assertTrue(pins.pending.isEmpty());
    }

    @Test
    public void sameUidButDifferentCardId_blocked_noPost() {
        ChangePinFlow f = editing();
        assertTrue(submit(f, "1357", "8642", "8642"));
        answerStatus(chip(UID, ChipStatus.ACTIVE, 3, 99L));
        assertEquals(State.CARD_CHANGED, f.state());
        assertTrue(pins.pending.isEmpty());
    }

    @Test
    public void cardBecameBlockedAtCheck_noPost() {
        ChangePinFlow f = editing();
        assertTrue(submit(f, "1357", "8642", "8642"));
        answerStatus(chip(UID, ChipStatus.PIN_BLOCKED, 0, 7L));
        assertEquals(State.BLOCKED, f.state());
        assertTrue(pins.pending.isEmpty());
    }

    @Test
    public void openOnlyForActiveRegisteredCard() {
        connect(SID, chip("0000000000000000", ChipStatus.BLANK, 3, null));
        assertEquals(State.UNAVAILABLE, flow().state());
        life.release();
        connect(SID2, chip(UID, ChipStatus.ACTIVE, 3, null)); // chưa có CardID trong MySQL
        ChangePinFlow f = flow();
        assertEquals(State.UNAVAILABLE, f.state());
        assertNull(f.target());
        assertFalse(submit(f, "1357", "8642", "8642"));
        life.release();
        connect(SID, chip(UID, ChipStatus.PIN_BLOCKED, 0, 7L));
        assertEquals(State.BLOCKED, flow().state());
        life.release();
        assertEquals(State.UNAVAILABLE, flow().state()); // không có phiên
        assertEquals(State.UNAVAILABLE, new ChangePinFlow(life, null).state()); // cờ tắt
        assertEquals(0, gets());
    }

    // 9. UNKNOWN → không retry
    @Test
    public void unknown502_noRetry_sessionAbandoned() {
        ChangePinFlow f = editing();
        submitAndPassCheck(f);
        pins.answer(http(502, "CARD_PIN_CHANGE_UNKNOWN"));
        assertEquals(State.UNKNOWN, f.state());
        assertFalse(f.canSubmit());
        assertFalse(submit(f, "1357", "8642", "8642"));
        assertEquals(1, pins.pending.size());
        assertEquals(1, invalidated.size());
        assertNull(life.session());
        assertTrue(f.message().contains("Chưa thể xác định PIN đã đổi hay chưa"));
    }

    @Test
    public void networkFailureOnPost_isUnknown_noRetry() {
        ChangePinFlow f = editing();
        submitAndPassCheck(f);
        pins.answer(Result.fail(Result.NETWORK, "timeout"));
        assertEquals(State.UNKNOWN, f.state());
        assertFalse(f.canSubmit());
        assertEquals(1, pins.pending.size());
    }

    @Test
    public void server500_isUnknown_noRetry() {
        ChangePinFlow f = editing();
        submitAndPassCheck(f);
        pins.answer(http(500, "INTERNAL_ERROR"));
        assertEquals(State.UNKNOWN, f.state());
        assertEquals(1, pins.pending.size());
    }

    // 10. Double tap → một lần gửi
    @Test
    public void doubleTap_sendsOnce() {
        ChangePinFlow f = editing();
        assertTrue(submit(f, "1357", "8642", "8642"));
        assertFalse(submit(f, "1357", "8642", "8642")); // đang CHECKING
        answerStatus(chip(UID, ChipStatus.ACTIVE, 3, 7L));
        assertFalse(submit(f, "1357", "8642", "8642")); // đang SENDING
        assertEquals(1, gets());
        assertEquals(1, pins.pending.size());
    }

    @Test
    public void errorMapping() {
        Object[][] cases = {
                {409, "CARD_PIN_BLOCKED", State.BLOCKED, false},
                {409, "CARD_NOT_REGISTERED", State.CARD_INVALID, false},
                {409, "CARD_NOT_ACTIVE", State.CARD_INVALID, false},
                {409, "CARD_PIN_NOT_VERIFIED", State.REJECTED, false},
                {502, "CARD_COMMAND_REJECTED", State.REJECTED, false},
                {404, "CARD_SESSION_NOT_FOUND", State.SESSION_LOST, true},
                {409, "CARD_MISMATCH", State.CARD_CHANGED, true},
                {409, "CARD_NOT_PRESENT", State.SESSION_LOST, true},
                {503, "CARD_READER_UNAVAILABLE", State.SESSION_LOST, true},
                {504, "CARD_TIMEOUT", State.SESSION_LOST, true},
                {502, "CARD_COMMUNICATION_FAILED", State.SESSION_LOST, true},
        };
        for (Object[] c : cases) {
            setUp();
            invalidated.clear();
            ChangePinFlow f = editing();
            submitAndPassCheck(f);
            pins.answer(http((int) c[0], (String) c[1]));
            assertEquals(c[1].toString(), c[2], f.state());
            assertEquals(c[1].toString(), c[3], !invalidated.isEmpty());
            assertEquals(1, pins.pending.size());
        }
    }

    @Test
    public void validation400_mapsFieldErrorsToFields() {
        ChangePinFlow f = editing();
        submitAndPassCheck(f);
        Map<String, String> fe = new LinkedHashMap<>();
        fe.put("newPin", "must differ from oldPin");
        pins.answer(Result.httpFail(400, "VALIDATION_FAILED", "x", fe));
        assertEquals(State.REJECTED, f.state());
        assertEquals("must differ from oldPin", f.fieldErrors().get(ChangePinFlow.F_NEW));
    }

    @Test
    public void cancelWhileChecking_wipesPin_andNeverSends() {
        ChangePinFlow f = editing();
        assertTrue(submit(f, "1357", "8642", "8642"));
        f.cancel(); // rời màn hình
        assertFalse(f.holdsPinForTest());
        answerStatus(chip(UID, ChipStatus.ACTIVE, 3, 7L));
        assertTrue(pins.pending.isEmpty());
    }

    @Test
    public void gateAdoptsVerifiedSession_afterSuccess_noRequest() {
        connect(SID, chip(UID, ChipStatus.ACTIVE, 3, 7L));
        CardPinGateTest.FakeRepo r = new CardPinGateTest.FakeRepo();
        CardPinGate g = new CardPinGate(r);
        g.bind(SID, chip(UID, ChipStatus.ACTIVE, 3, 7L));
        assertFalse(g.adoptVerified(SID2, 3)); // phiên khác
        assertTrue(g.adoptVerified(SID, 3));
        assertEquals(CardPinGate.Phase.VERIFIED, g.phase());
        assertNotNull(g.message());
        assertTrue(r.calls.isEmpty());
    }

    @Test
    public void renderCalledOnTransitions() {
        ChangePinFlow f = editing();
        int before = renders;
        submitAndPassCheck(f);
        pins.answer(Result.ok(ok()));
        assertTrue(renders >= before + 3);
    }
}
