package com.smartlibrary.app.viewmodel;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.smartlibrary.app.model.CardSession;
import com.smartlibrary.app.model.ChipStatus;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.viewmodel.IssueSessionGate.State;

import org.junit.Before;
import org.junit.Test;

/**
 * BL-3 (M2B.5): kiểm phiên ở bước Xác nhận trước ISSUE_CARD. Unit test thuần (repository giả, callback do test điều
 * khiển, đồng hồ giả). Không có request thật.
 */
public class IssueSessionGateTest {
    private static final String READER = "JAVACOS Virtual Contact Reader 0";
    private static final String OTHER_READER = "JAVACOS Virtual Contactless Reader 1";
    private static final String SID1 = "11111111-1111-4111-8111-111111111111";
    private static final String SID2 = "22222222-2222-4222-8222-222222222222";

    private CardSessionLifecycleTest.FakeRepo repo;
    private CardSessionLifecycle life;
    private long now = 1_000_000L;
    private IssueSessionGate gate;
    private int renders;

    private static ChipStatus chip(String state) {
        return new ChipStatus(ChipStatus.BLANK.equals(state) ? "0000000000000000" : "63919D6BCCF77C08", state, 3, 5,
                "2026-12-03T14:00:00Z", null, null);
    }

    private static CardSession session(String sid, String reader) {
        return new CardSession(sid, reader, "CONNECTED", null, chip(ChipStatus.BLANK));
    }

    private static <T> Result<T> http(int status, String code) { return Result.httpFail(status, code, code, null); }

    @Before
    public void setUp() {
        repo = new CardSessionLifecycleTest.FakeRepo();
        life = new CardSessionLifecycle(repo);
        gate = new IssueSessionGate(life, READER, () -> now);
        // Mô phỏng UI: mỗi thay đổi → vẽ lại bước Xác nhận → autoCheck (như stepConfirm) — không được sinh request lặp.
        CardSessionLifecycle.Listener rerender = new CardSessionLifecycle.Listener() {
            @Override public void onChanged() { renders++; gate.autoCheck(); }

            @Override public void onNotice(String message) {}
        };
        life.setListener(rerender);
        gate.setListener(() -> { renders++; gate.autoCheck(); });
    }

    private void connect(String sid, String reader) {
        assertTrue(life.open(reader));
        repo.opens.get(repo.opens.size() - 1).onResult(Result.ok(session(sid, reader)));
    }

    private int gets() {
        int n = 0;
        for (String c : repo.calls) if (c.startsWith("GET ")) n++;
        return n;
    }

    private void answerStatus(Result<ChipStatus> r) { repo.statuses.get(repo.statuses.size() - 1).onResult(r); }

    @Test
    public void blank_afterSingleGet_allowsIssue_onSameSession() {
        connect(SID1, READER); // listener → autoCheck → GET
        assertEquals(State.CHECKING, gate.state());
        assertEquals(1, gets());
        answerStatus(Result.ok(chip(ChipStatus.BLANK)));
        assertEquals(State.BLANK_OK, gate.state());
        assertTrue(gate.allowsIssue());
        assertEquals(SID1, gate.verifiedSessionId());
        assertEquals("GET " + SID1, repo.calls.get(1));
        assertEquals(1, gets()); // nhiều lần vẽ lại sau đó không sinh GET mới
        assertTrue(renders > 2);
        IssueFlow f = IssueFlowTestAccess.readyFlow(4L, SID1);
        assertTrue(gate.prepare(f));
        assertEquals(SID1, f.sessionId());
    }

    @Test
    public void autoCheck_isOncePerSession_evenWhenRenderedRepeatedly() {
        connect(SID1, READER);
        answerStatus(Result.ok(chip(ChipStatus.BLANK)));
        for (int i = 0; i < 50; i++) assertFalse(gate.autoCheck());
        assertEquals(1, gets());
    }

    @Test
    public void doubleCheck_whilePending_sendsOneRequest() {
        connect(SID1, READER);
        assertFalse(gate.check()); // đang CHECKING
        assertEquals(1, gets());
    }

    @Test
    public void expired404_blocksIssue_onOldSession_andFlowKeepsOldSession() {
        connect(SID1, READER);
        answerStatus(http(404, "CARD_SESSION_NOT_FOUND"));
        assertEquals(State.EXPIRED, gate.state());
        assertEquals("CARD_SESSION_NOT_FOUND", gate.sessionErrorCode());
        assertFalse(gate.allowsIssue());
        assertNull(gate.verifiedSessionId());
        IssueFlow f = IssueFlowTestAccess.readyFlow(4L, SID1);
        assertFalse(gate.prepare(f));
        assertEquals(SID1, f.sessionId());
        assertFalse(gate.check()); // không có phiên → không gửi GET
        assertEquals(1, gets());
        assertFalse(repo.calls.contains("DELETE " + SID1)); // 404: phiên đã mất, không DELETE thêm
    }

    @Test
    public void reconnect_newSessionCheckedBlank_rebindsReadyFlow_keepingKeyAndPuk() {
        IssueFlow f = IssueFlowTestAccess.readyFlow(4L, SID1);
        String key = f.idempotencyKey;
        connect(SID1, READER);
        answerStatus(http(404, "CARD_SESSION_NOT_FOUND"));
        assertEquals(State.EXPIRED, gate.state());

        assertTrue(life.open(READER)); // người dùng bấm "Mở phiên mới"
        assertEquals(State.RECONNECTING, gate.state());
        assertFalse(gate.allowsIssue());
        repo.opens.get(repo.opens.size() - 1).onResult(Result.ok(session(SID2, READER)));
        assertEquals(State.CHECKING, gate.state()); // tự kiểm BLANK một lần cho phiên mới, KHÔNG gửi ISSUE
        assertEquals("GET " + SID2, repo.calls.get(repo.calls.size() - 1));
        answerStatus(Result.ok(chip(ChipStatus.BLANK)));
        assertEquals(State.BLANK_OK, gate.state());
        assertEquals(SID2, gate.verifiedSessionId());

        assertTrue(gate.prepare(f));
        assertEquals(SID2, f.sessionId());
        assertEquals(key, f.idempotencyKey);
        assertTrue(f.hasSecrets());
        assertTrue(f.isPukAcknowledged());
        assertEquals(0, f.sends());
        assertEquals(IssueFlow.State.READY, f.state());
    }

    @Test
    public void readerBusy_onReopen_isReported_andBlocksIssue() {
        connect(SID1, READER);
        answerStatus(http(404, "CARD_SESSION_NOT_FOUND"));
        assertTrue(life.open(READER));
        repo.opens.get(repo.opens.size() - 1).onResult(http(409, "CARD_READER_BUSY"));
        assertEquals(State.READER_BUSY, gate.state());
        assertFalse(gate.allowsIssue());
    }

    @Test
    public void readerBusy_onStatus_keepsSession_unavailable_thenRecheckOk() {
        connect(SID1, READER);
        answerStatus(http(409, "CARD_READER_BUSY"));
        assertEquals(State.UNAVAILABLE, gate.state());
        assertEquals("CARD_READER_BUSY", gate.lastError().code);
        assertFalse(gate.allowsIssue());
        assertTrue(gate.check()); // người dùng bấm "Kiểm tra lại"
        answerStatus(Result.ok(chip(ChipStatus.BLANK)));
        assertEquals(State.BLANK_OK, gate.state());
        assertEquals(2, gets());
    }

    @Test
    public void networkTimeout_onStatus_isUnavailable_notExpired() {
        connect(SID1, READER);
        answerStatus(Result.fail(Result.NETWORK, "Không kết nối được máy chủ"));
        assertEquals(State.UNAVAILABLE, gate.state());
        assertEquals(CardSessionLifecycle.Phase.CONNECTED, life.phase());
        assertFalse(gate.allowsIssue());
    }

    @Test
    public void notBlank_blocksIssue() {
        connect(SID1, READER);
        answerStatus(Result.ok(chip(ChipStatus.ACTIVE)));
        assertEquals(State.NOT_BLANK, gate.state());
        assertEquals(ChipStatus.ACTIVE, gate.observedState());
        assertFalse(gate.allowsIssue());
        assertFalse(gate.prepare(IssueFlowTestAccess.readyFlow(4L, SID1)));
    }

    @Test
    public void staleCheck_requiresRecheck_beforeIssue() {
        connect(SID1, READER);
        answerStatus(Result.ok(chip(ChipStatus.BLANK)));
        now += IssueSessionGate.FRESH_MS - 1;
        assertTrue(gate.allowsIssue());
        now += 1;
        assertEquals(State.UNCHECKED, gate.state());
        assertFalse(gate.allowsIssue());
        assertFalse(gate.prepare(IssueFlowTestAccess.readyFlow(4L, SID1)));
        assertTrue(gate.check());
        answerStatus(Result.ok(chip(ChipStatus.BLANK)));
        assertTrue(gate.allowsIssue());
    }

    @Test
    public void wrongReader_noRequest_noIssue() {
        connect(SID1, OTHER_READER);
        assertEquals(State.WRONG_READER, gate.state());
        assertFalse(gate.check());
        assertEquals(0, gets());
        assertFalse(gate.allowsIssue());
    }

    @Test
    public void sessionReplacedDuringCheck_oldVerdictIgnored() {
        connect(SID1, READER);
        life.close(); // rút thẻ khi GET đang chạy
        repo.closes.get(0).onResult(Result.ok(null));
        answerStatus(Result.ok(chip(ChipStatus.BLANK))); // callback cũ bị bỏ qua (generation)
        assertFalse(gate.allowsIssue());
        assertEquals(State.EXPIRED, gate.state());
    }

    @Test
    public void rebind_onlyBeforeFirstSend() {
        IssueFlow f = IssueFlowTestAccess.readyFlow(4L, SID1);
        IssueFlowTest.FakeRepo issues = new IssueFlowTest.FakeRepo();
        assertTrue(f.send(issues));
        f.onIssue(Result.fail(Result.NETWORK, "timeout")); // RETRY_SAME: body cố định
        assertEquals(IssueFlow.State.RETRY_SAME, f.state());
        assertFalse(f.rebindSession(SID2));
        assertEquals(SID1, f.sessionId());

        connect(SID2, READER);
        answerStatus(Result.ok(chip(ChipStatus.BLANK)));
        assertFalse(gate.prepare(f)); // không đổi phiên cho flow đã gửi
        assertEquals(SID1, f.sessionId());
    }
}
