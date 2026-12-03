package com.smartlibrary.app.viewmodel;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.smartlibrary.app.model.ChipStatus;
import com.smartlibrary.app.model.IssuedCard;
import com.smartlibrary.app.model.OneTimeSecret;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.repository.CardIssueRepository;
import com.smartlibrary.app.repository.RepoCallback;
import com.smartlibrary.app.viewmodel.IssueFlow.State;

import org.junit.Before;
import org.junit.Test;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Idempotency / UNKNOWN / reconcile phía Android — REST M2 v1.0 APPROVED §1.4–1.5, §2, §5 (repository giả).
 * KHÔNG phải kiểm thử với Backend thật.
 */
public class IssueFlowTest {
    private static final long STUDENT = 14L;

    /** Repository giả: ghi lại MỌI lần gửi (bản sao key/body) và giữ callback. */
    static final class FakeRepo implements CardIssueRepository {
        final List<String> bodies = new ArrayList<>();
        final List<RepoCallback<IssuedCard>> issues = new ArrayList<>();
        final List<String> reconciles = new ArrayList<>();
        final List<RepoCallback<IssuedCard>> reconcileCbs = new ArrayList<>();

        @Override
        public void issue(String key, String sessionId, long studentId, char[] pin, char[] puk, String expiresOn,
                          RepoCallback<IssuedCard> cb) {
            bodies.add(key + "|" + sessionId + "|" + studentId + "|" + new String(pin) + "|" + new String(puk) + "|" + expiresOn);
            issues.add(cb);
        }

        @Override
        public void reconcile(long operationId, String sessionId, RepoCallback<IssuedCard> cb) {
            reconciles.add(operationId + "|" + sessionId);
            reconcileCbs.add(cb);
        }

        void answer(Result<IssuedCard> r) { issues.get(issues.size() - 1).onResult(r); }

        void answerReconcile(Result<IssuedCard> r) { reconcileCbs.get(reconcileCbs.size() - 1).onResult(r); }
    }

    private FakeRepo repo;
    private PendingIssueStore.Memory store;
    private IssueRegistry registry;

    static IssuedCard issued(String status, boolean replayed) {
        return new IssuedCard(122, status, 229, "A1B2C3D4E5F60718", STUDENT, "ISSUED", "ACTIVE", "2030-12-31",
                "2026-12-03T10:17:30.237Z", replayed, null);
    }

    static <T> Result<T> http(int status, String code, Map<String, Object> details) {
        return Result.httpFail(status, code, code, null, -1, details);
    }

    static Map<String, Object> details(Object... kv) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    private IssueCardDraft.Command cmd() {
        IssueCardDraft d = new IssueCardDraft(() -> IssueCardDraftTest.NOW);
        com.smartlibrary.app.model.Reader r = IssueCardDraftTest.student("PCSC-TEST-01", "Sinh viên thử", "PCSC QA", "2004-12-03");
        r.id = String.valueOf(STUDENT);
        d.setStudent(r);
        d.setSession(IssueCardDraftTest.session(ChipStatus.BLANK));
        d.setExpiresOn("2030-12-31");
        d.setPin("908172".toCharArray());
        d.setPinConfirm("908172".toCharArray());
        IssueCardDraft.Command c = d.build();
        d.clearPin();
        return c;
    }

    @Before
    public void setUp() {
        repo = new FakeRepo();
        store = new PendingIssueStore.Memory();
        registry = new IssueRegistry(store, new SecureRandom());
    }

    private IssueFlow readyFlow() {
        IssueFlow f = registry.start(cmd());
        assertNotNull(f);
        f.acknowledgePuk();
        return f;
    }

    @Test
    public void puk_8digits_secureRandom_keyIsUuid() {
        IssueFlow f = registry.start(cmd());
        OneTimeSecret s = f.pukForDisplay();
        assertNotNull(s);
        assertTrue(s.reveal().matches("\\d{8}"));
        assertTrue(f.idempotencyKey.matches("^[A-Za-z0-9._:-]{8,80}$"));
        assertTrue(f.idempotencyKey.matches("[0-9a-f-]{36}"));
        assertFalse(f.toString().contains(s.reveal()));
        s.wipe();
    }

    @Test
    public void cannotSend_untilLibrarianAcknowledgesPuk() {
        IssueFlow f = registry.start(cmd());
        assertFalse(f.canSend());
        assertFalse(registry.send(f, repo));
        assertTrue(repo.bodies.isEmpty());
        f.acknowledgePuk();
        assertNull(f.pukForDisplay()); // không hiển thị lại sau khi xác nhận
        assertTrue(registry.send(f, repo));
        assertEquals(1, repo.bodies.size());
    }

    @Test
    public void success201_wipesSecrets_clearsMarker() {
        IssueFlow f = readyFlow();
        registry.send(f, repo);
        assertNotNull(store.get(STUDENT)); // dấu vết ghi TRƯỚC khi gửi
        repo.answer(Result.ok(issued("SUCCEEDED", false)));
        assertEquals(State.SUCCEEDED, f.state());
        assertFalse(f.hasSecrets());
        assertNull(store.get(STUDENT));
        assertEquals(229, f.issued().cardId);
    }

    @Test
    public void doubleSend_whileSending_isRejected() {
        IssueFlow f = readyFlow();
        assertTrue(registry.send(f, repo));
        assertFalse(registry.send(f, repo));
        assertFalse(f.send(repo));
        assertEquals(1, repo.bodies.size());
    }

    @Test
    public void otherStudentCannotIssue_whileOneIsSending() {
        IssueFlow f = readyFlow();
        registry.send(f, repo);
        IssueCardDraft.Command c2 = cmd();
        IssueFlow g = new IssueFlow(c2, store, new SecureRandom()); // sinh viên khác (giả lập)
        g.acknowledgePuk();
        assertTrue(registry.anyBusy());
        assertFalse(registry.send(g, repo));
        assertEquals(1, repo.bodies.size());
    }

    @Test
    public void networkError_noAutoRetry_manualRetryUsesSameKeyAndBody() {
        IssueFlow f = readyFlow();
        registry.send(f, repo);
        repo.answer(Result.fail(Result.NETWORK, "mất mạng"));
        assertEquals(State.RETRY_SAME, f.state());
        assertEquals(1, repo.bodies.size()); // không tự gửi lại
        assertTrue(f.hasSecrets());
        assertNotNull(store.get(STUDENT));
        assertTrue(registry.send(f, repo)); // người dùng bấm "Gửi lại yêu cầu cũ"
        assertEquals(2, repo.bodies.size());
        assertEquals(repo.bodies.get(0), repo.bodies.get(1)); // cùng key, cùng PIN/PUK, cùng sessionId/expiresOn
        repo.answer(Result.ok(issued("SUCCEEDED", true)));    // 200 replayed
        assertEquals(State.SUCCEEDED, f.state());
        assertTrue(f.issued().replayed);
    }

    @Test
    public void retry_neverRegeneratesPukOrKey() {
        IssueFlow f = readyFlow();
        String key = f.idempotencyKey;
        registry.send(f, repo);
        repo.answer(http(500, "INTERNAL_ERROR", null));
        assertEquals(State.RETRY_SAME, f.state());
        registry.send(f, repo);
        repo.answer(http(409, "CARD_OPERATION_IN_PROGRESS", null));
        registry.send(f, repo);
        assertEquals(key, f.idempotencyKey);
        assertEquals(repo.bodies.get(0), repo.bodies.get(1));
        assertEquals(repo.bodies.get(1), repo.bodies.get(2));
        assertNull(f.pukForDisplay());
        // không thể bắt đầu lần phát hành mới (PUK mới) khi chưa có kết quả cuối
        assertNull(registry.start(cmd()));
    }

    @Test
    public void unknown502_locks_keepsOperationId_noRetry() {
        IssueFlow f = readyFlow();
        registry.send(f, repo);
        repo.answer(http(502, "CARD_OPERATION_UNKNOWN", details("operationId", 122.0, "cardId", 229.0)));
        assertEquals(State.UNKNOWN, f.state());
        assertEquals(122, f.operationId());
        assertFalse(f.canSend());
        assertFalse(registry.send(f, repo));
        assertFalse(f.hasSecrets());
        assertEquals(1, repo.bodies.size());
        assertNull(registry.start(cmd())); // khoá phát hành lại
        assertEquals(122, store.get(STUDENT).operationId);
    }

    @Test
    public void reconcile200_succeeds() {
        IssueFlow f = readyFlow();
        registry.send(f, repo);
        repo.answer(http(502, "CARD_OPERATION_UNKNOWN", details("operationId", 122.0)));
        assertTrue(registry.reconcile(f, repo, "new-session"));
        assertEquals(State.RECONCILING, f.state());
        assertEquals("122|new-session", repo.reconciles.get(0));
        repo.answerReconcile(Result.ok(issued("RECONCILED", false)));
        assertEquals(State.SUCCEEDED, f.state());
        assertTrue(f.issued().isReconciled());
        assertNull(store.get(STUDENT));
        assertEquals(1, repo.bodies.size()); // không ISSUE lần hai
    }

    @Test
    public void reconcileMismatchBlank_staysUnknown_noSecondIssue() {
        IssueFlow f = readyFlow();
        registry.send(f, repo);
        repo.answer(http(502, "CARD_OPERATION_UNKNOWN", details("operationId", 122.0)));
        registry.reconcile(f, repo, "s2");
        repo.answerReconcile(http(409, "CARD_MISMATCH", details("operationId", 122.0, "observedState", "BLANK")));
        assertEquals(State.UNKNOWN, f.state());
        assertEquals("BLANK", f.observedState());
        assertNull(registry.start(cmd()));
        registry.reconcile(f, repo, "s3");
        repo.answerReconcile(http(409, "CARD_MISMATCH", details("operationId", 122.0, "observedState", "ACTIVE")));
        assertEquals(State.UNKNOWN, f.state());
        assertEquals("ACTIVE", f.observedState());
        registry.reconcile(f, repo, "s4");
        repo.answerReconcile(Result.fail(Result.NETWORK, "mất mạng"));
        assertEquals(State.UNKNOWN, f.state());
        assertEquals(1, repo.bodies.size());
        assertNotNull(store.get(STUDENT));
    }

    @Test
    public void reconcileOperationFailed_releases() {
        IssueFlow f = readyFlow();
        registry.send(f, repo);
        repo.answer(http(502, "CARD_OPERATION_UNKNOWN", details("operationId", 122.0)));
        registry.reconcile(f, repo, "s2");
        repo.answerReconcile(http(422, "CARD_OPERATION_FAILED", details("operationId", 122.0)));
        assertEquals(State.FAILED, f.state());
        assertNull(store.get(STUDENT));
        IssueFlow g = registry.start(cmd());
        assertNotNull(g);
        assertNotEquals(f.idempotencyKey, g.idempotencyKey);
    }

    @Test
    public void definiteFailures_wipe_andAllowNewFlowWithNewKeyAndPuk() {
        String[][] cases = {
                {"400", "VALIDATION_FAILED"}, {"422", "CARD_PROFILE_NOT_ENCODABLE"}, {"409", "STUDENT_ALREADY_HAS_CARD"},
                {"409", "CARD_NOT_BLANK"}, {"409", "IDEMPOTENCY_KEY_REUSED"}, {"404", "CARD_SESSION_NOT_FOUND"},
                {"404", "STUDENT_NOT_FOUND"}, {"502", "CARD_COMMAND_REJECTED"}, {"502", "CARD_COMMUNICATION_FAILED"},
                {"504", "CARD_TIMEOUT"}, {"503", "CARD_READER_UNAVAILABLE"}, {"422", "CARD_OPERATION_FAILED"}, {"403", "ACCESS_DENIED"}};
        String lastPukKey = null;
        for (String[] c : cases) {
            IssueFlow f = readyFlow();
            registry.send(f, repo);
            repo.answer(http(Integer.parseInt(c[0]), c[1], details("operationId", 7.0)));
            assertEquals(c[1], State.FAILED, f.state());
            assertFalse(c[1], f.hasSecrets());
            assertNull(c[1], store.get(STUDENT));
            String body = repo.bodies.get(repo.bodies.size() - 1);
            String pukKey = body.split("\\|")[0] + body.split("\\|")[4];
            assertNotEquals(c[1], lastPukKey, pukKey); // lần mới: key mới + PUK mới
            lastPukKey = pukKey;
        }
    }

    @Test
    public void uncertainCodes() {
        assertTrue(IssueFlow.isUncertain(Result.fail(Result.NETWORK, "x")));
        assertTrue(IssueFlow.isUncertain(Result.fail(Result.BAD_RESPONSE, "x")));
        assertTrue(IssueFlow.isUncertain(http(409, "CARD_OPERATION_IN_PROGRESS", null)));
        assertTrue(IssueFlow.isUncertain(http(409, "CARD_READER_BUSY", null)));
        assertTrue(IssueFlow.isUncertain(http(500, "INTERNAL_ERROR", null)));
        assertFalse(IssueFlow.isUncertain(http(502, "CARD_COMMAND_REJECTED", null)));
        assertFalse(IssueFlow.isUncertain(http(409, "CARD_NOT_BLANK", null)));
    }

    @Test
    public void cancelBeforeSend_wipes_newFlowGetsNewPuk() {
        IssueFlow f = registry.start(cmd());
        String puk1 = f.pukForDisplay().reveal();
        assertTrue(f.cancel());
        assertFalse(f.hasSecrets());
        IssueFlow g = registry.start(cmd());
        assertNotSame(f, g);
        assertNotEquals(f.idempotencyKey, g.idempotencyKey);
        assertNotNull(puk1);
    }

    private static void assertNotSame(Object a, Object b) { assertFalse(a == b); }

    @Test
    public void logout_whileRetryPending_becomesUnverified_noResend() {
        IssueFlow f = readyFlow();
        registry.send(f, repo);
        repo.answer(Result.fail(Result.NETWORK, "x"));
        registry.wipeSecrets();
        assertEquals(State.UNVERIFIED, f.state());
        assertFalse(f.canSend());
        assertFalse(registry.send(f, repo));
        assertEquals(1, repo.bodies.size());
        assertNull(registry.start(cmd()));
    }

    @Test
    public void lateResponseAfterLogout_stillSettles() {
        IssueFlow f = readyFlow();
        registry.send(f, repo);
        registry.wipeSecrets();
        repo.answer(Result.ok(issued("SUCCEEDED", false)));
        assertEquals(State.SUCCEEDED, f.state());
    }

    @Test
    public void appRestart_markerWithoutOperationId_unverified_checkByStatus() {
        IssueFlow f = readyFlow();
        registry.send(f, repo);
        // app bị đóng khi đang chờ: RAM mất, dấu vết (không bí mật) còn
        IssueRegistry after = new IssueRegistry(store, new SecureRandom());
        IssueFlow r = after.find(STUDENT);
        assertNotNull(r);
        assertEquals(State.UNVERIFIED, r.state());
        assertEquals(f.idempotencyKey, r.idempotencyKey);
        assertFalse(r.hasSecrets());
        assertNull(after.start(cmd())); // không tạo ISSUE mới khi chưa xác minh
        // thẻ BLANK: chưa xác minh được; chỉ cho thủ thư chủ động bỏ khoá
        assertFalse(r.checkWithStatus(new ChipStatus("0000000000000000", ChipStatus.BLANK, 3, 5, null, null, null)));
        assertTrue(r.canReleaseAfterBlankCheck());
        assertTrue(r.releaseAfterBlankCheck());
        assertNull(store.get(STUDENT));
        assertNotNull(after.start(cmd()));
    }

    @Test
    public void appRestart_verifiedByStatus_whenCardBoundToStudent() {
        IssueFlow f = readyFlow();
        registry.send(f, repo);
        IssueRegistry after = new IssueRegistry(store, new SecureRandom());
        IssueFlow r = after.find(STUDENT);
        assertFalse(r.canReleaseAfterBlankCheck());
        assertTrue(r.checkWithStatus(new ChipStatus("A1B2C3D4E5F60718", ChipStatus.ACTIVE, 3, 5, null, 229L, STUDENT)));
        assertEquals(State.SUCCEEDED, r.state());
        assertNull(store.get(STUDENT));
    }

    @Test
    public void appRestart_markerWithOperationId_unknown_reconcilable() {
        IssueFlow f = readyFlow();
        registry.send(f, repo);
        repo.answer(http(502, "CARD_OPERATION_UNKNOWN", details("operationId", 122.0)));
        IssueRegistry after = new IssueRegistry(store, new SecureRandom());
        IssueFlow r = after.find(STUDENT);
        assertEquals(State.UNKNOWN, r.state());
        assertEquals(122, r.operationId());
        assertFalse(r.canReleaseAfterBlankCheck());
        assertTrue(after.reconcile(r, repo, "s9"));
        assertEquals("122|s9", repo.reconciles.get(0));
    }

    @Test
    public void unknownWithoutOperationId_isUnverified() {
        IssueFlow f = readyFlow();
        registry.send(f, repo);
        repo.answer(http(502, "CARD_OPERATION_UNKNOWN", null));
        assertEquals(State.UNVERIFIED, f.state());
        assertFalse(registry.reconcile(f, repo, "s"));
    }

    @Test
    public void startReplacesUnsentFlow_sameInstanceWhileBlocking() {
        IssueFlow f = readyFlow();
        registry.send(f, repo);
        repo.answer(Result.fail(Result.NETWORK, "x"));
        assertSame(f, registry.find(STUDENT));
    }
}
