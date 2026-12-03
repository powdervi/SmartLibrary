package com.smartlibrary.app.viewmodel;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.smartlibrary.app.model.ChipStatus;
import com.smartlibrary.app.model.PinVerification;
import com.smartlibrary.app.model.ProtectedProfile;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.repository.CardPinRepository;
import com.smartlibrary.app.repository.RepoCallback;
import com.smartlibrary.app.viewmodel.CardPinGate.Phase;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Cổng PIN → hồ sơ bảo vệ (repository giả; mã lỗi/HTTP theo REST M2 DRAFT §0.2–§4, Backend 9c5f591).
 * Logic Android — KHÔNG phải kiểm thử với Backend thật.
 */
public class CardPinGateTest {
    private static final String SID = "s-1";

    static final class FakeRepo implements CardPinRepository {
        final List<String> calls = new ArrayList<>();
        final List<char[]> pins = new ArrayList<>();
        final List<RepoCallback<PinVerification>> verifies = new ArrayList<>();
        final List<RepoCallback<ProtectedProfile>> profiles = new ArrayList<>();

        @Override public void verifyPin(String sessionId, char[] pin, RepoCallback<PinVerification> cb) {
            calls.add("VERIFY " + sessionId); pins.add(pin); verifies.add(cb);
        }

        @Override public void profile(String sessionId, RepoCallback<ProtectedProfile> cb) {
            calls.add("PROFILE " + sessionId); profiles.add(cb);
        }
    }

    private FakeRepo repo;
    private CardPinGate gate;
    private final List<Result<?>> invalid = new ArrayList<>();

    private static ChipStatus status(String state, int pin) {
        return new ChipStatus("F102030405060708", state, pin, 5, "2026-12-03T09:00:00Z", 41L, 2L);
    }

    private static ProtectedProfile prof(String birth) {
        return new ProtectedProfile("F102030405060708", "PCSC-TEST-01", "Sinh viên thử", birth, "PCSC QA", "2030-12-31",
                "2026-12-03T10:20:40.513Z");
    }

    private static Result<PinVerification> verified(int tries) {
        return Result.ok(new PinVerification("F102030405060708", "ACTIVE", tries, "2026-12-03T10:20:01.120Z"));
    }

    private static <T> Result<T> http(int status, String code, int tries) {
        return Result.httpFail(status, code, code, null, tries,
                tries < 0 ? null : Collections.<String, Object>singletonMap("pinTriesLeft", (double) tries));
    }

    @Before
    public void setUp() {
        repo = new FakeRepo();
        gate = new CardPinGate(repo);
        gate.setListener(new CardPinGate.Listener() {
            @Override public void onChanged() {}

            @Override public void onSessionInvalid(Result<?> r) { invalid.add(r); }
        });
        gate.bind(SID, status(ChipStatus.ACTIVE, 3));
    }

    private void unlock() {
        assertTrue(gate.verify("1234".toCharArray()));
        repo.verifies.get(repo.verifies.size() - 1).onResult(verified(3));
        repo.profiles.get(repo.profiles.size() - 1).onResult(Result.ok(prof("2004-05-06")));
        assertEquals(Phase.UNLOCKED, gate.phase());
    }

    @Test
    public void beforeVerify_onlyStatus_noProtectedData() {
        assertEquals(Phase.LOCKED, gate.phase());
        assertNull(gate.profile());
        assertEquals(3, gate.triesLeft());
        assertTrue(repo.calls.isEmpty());
    }

    @Test
    public void verify200_thenProfile_unlocked() {
        assertTrue(gate.verify("1234".toCharArray()));
        assertEquals(Phase.VERIFYING, gate.phase());
        assertNull(gate.profile());
        repo.verifies.get(0).onResult(verified(3));
        assertEquals(Phase.LOADING_PROFILE, gate.phase());
        assertNull(gate.profile());
        repo.profiles.get(0).onResult(Result.ok(prof("2004-05-06")));
        assertEquals(Phase.UNLOCKED, gate.phase());
        assertEquals("PCSC-TEST-01", gate.profile().studentCode);
        assertEquals("[VERIFY " + SID + ", PROFILE " + SID + "]", repo.calls.toString());
    }

    @Test
    public void profile_birthDateNull_isAccepted() {
        gate.verify("1234".toCharArray());
        repo.verifies.get(0).onResult(verified(3));
        repo.profiles.get(0).onResult(Result.ok(prof(null)));
        assertEquals(Phase.UNLOCKED, gate.phase());
        assertNull(gate.profile().birthDate);
    }

    @Test
    public void callerPinArray_isWiped_repoGetsCopy() {
        char[] pin = "123456".toCharArray();
        gate.verify(pin);
        for (char c : pin) assertEquals('\0', c);
        assertEquals("123456", new String(repo.pins.get(0)));
    }

    @Test
    public void invalidPinFormat_notSent() {
        assertFalse(gate.verify("12".toCharArray()));
        assertFalse(gate.verify("12a4".toCharArray()));
        assertFalse(gate.verify("1234567".toCharArray()));
        assertTrue(repo.calls.isEmpty());
        assertEquals(Phase.LOCKED, gate.phase());
    }

    @Test
    public void incorrect422_updatesTries_noAutoRetry() {
        gate.verify("1111".toCharArray());
        repo.verifies.get(0).onResult(http(422, "CARD_PIN_INCORRECT", 2));
        assertEquals(Phase.LOCKED, gate.phase());
        assertEquals(2, gate.triesLeft());
        assertTrue(gate.message().contains("Còn 2 lần thử"));
        assertNull(gate.profile());
        assertEquals(1, repo.verifies.size());
        assertTrue(invalid.isEmpty());
        // người dùng nhập lại thủ công → gửi lần 2
        assertTrue(gate.verify("2222".toCharArray()));
        assertEquals(2, repo.verifies.size());
    }

    @Test
    public void incorrect422_zeroLeft_blocked() {
        gate.verify("1111".toCharArray());
        repo.verifies.get(0).onResult(http(422, "CARD_PIN_INCORRECT", 0));
        assertEquals(Phase.BLOCKED, gate.phase());
        assertFalse(gate.verify("1234".toCharArray()));
    }

    @Test
    public void blocked409_fromServer() {
        gate.verify("1111".toCharArray());
        repo.verifies.get(0).onResult(http(409, "CARD_PIN_BLOCKED", 0));
        assertEquals(Phase.BLOCKED, gate.phase());
        assertEquals(0, gate.triesLeft());
        assertTrue(invalid.isEmpty()); // phiên vẫn còn
    }

    @Test
    public void blockedCard_fromStatus_cannotVerify() {
        gate.bind("s-2", status(ChipStatus.PIN_BLOCKED, 0));
        assertEquals(Phase.BLOCKED, gate.phase());
        assertFalse(gate.verify("1234".toCharArray()));
        assertTrue(repo.calls.isEmpty());
    }

    @Test
    public void blankAndDestroyed_fromStatus_noPinPad() {
        gate.bind("s-2", status(ChipStatus.BLANK, 3));
        assertEquals(Phase.NOT_ISSUED, gate.phase());
        assertFalse(gate.verify("1234".toCharArray()));
        gate.bind("s-3", status(ChipStatus.DESTROYED, 0));
        assertEquals(Phase.DESTROYED, gate.phase());
        assertTrue(repo.calls.isEmpty());
    }

    @Test
    public void notIssued_and_destroyed_fromServer() {
        gate.verify("1234".toCharArray());
        repo.verifies.get(0).onResult(http(409, "CARD_NOT_ISSUED", -1));
        assertEquals(Phase.NOT_ISSUED, gate.phase());
        gate.bind("s-2", status(ChipStatus.ACTIVE, 3));
        gate.verify("1234".toCharArray());
        repo.verifies.get(1).onResult(http(409, "CARD_DESTROYED", -1));
        assertEquals(Phase.DESTROYED, gate.phase());
        assertTrue(invalid.isEmpty());
    }

    @Test
    public void sessionNotFound404_onVerify_reportsInvalid() {
        gate.verify("1234".toCharArray());
        repo.verifies.get(0).onResult(http(404, "CARD_SESSION_NOT_FOUND", -1));
        assertEquals(1, invalid.size());
        assertNull(gate.profile());
    }

    @Test
    public void mismatch409_and_transport502_onVerify_reportInvalid() {
        gate.verify("1234".toCharArray());
        repo.verifies.get(0).onResult(http(409, "CARD_MISMATCH", -1));
        gate.bind("s-2", status(ChipStatus.ACTIVE, 3));
        gate.verify("1234".toCharArray());
        repo.verifies.get(1).onResult(http(502, "CARD_COMMUNICATION_FAILED", -1));
        assertEquals(2, invalid.size());
    }

    @Test
    public void validation400_or_readerBusy409_keepsSession() {
        gate.verify("1234".toCharArray());
        repo.verifies.get(0).onResult(http(400, "VALIDATION_FAILED", -1));
        assertEquals(Phase.LOCKED, gate.phase());
        gate.verify("1234".toCharArray());
        repo.verifies.get(1).onResult(http(409, "CARD_READER_BUSY", -1));
        assertEquals(Phase.LOCKED, gate.phase());
        assertTrue(invalid.isEmpty());
    }

    @Test
    public void networkError_onVerify_unknownAttempt_noRetry() {
        gate.verify("1234".toCharArray());
        repo.verifies.get(0).onResult(Result.fail(Result.NETWORK, "Không kết nối được máy chủ."));
        assertEquals(Phase.LOCKED, gate.phase());
        assertTrue(gate.message().contains("đọc lại trạng thái"));
        assertEquals(1, repo.verifies.size());
        assertTrue(invalid.isEmpty());
    }

    @Test
    public void profileBeforeVerify_409_backToLocked() {
        gate.verify("1234".toCharArray());
        repo.verifies.get(0).onResult(verified(3));
        repo.profiles.get(0).onResult(http(409, "CARD_PIN_NOT_VERIFIED", -1));
        assertEquals(Phase.LOCKED, gate.phase());
        assertNull(gate.profile());
        assertTrue(invalid.isEmpty());
        assertTrue(gate.verify("1234".toCharArray())); // nhập PIN lại được
    }

    @Test
    public void profile502_responseInvalid_reportsInvalid() {
        gate.verify("1234".toCharArray());
        repo.verifies.get(0).onResult(verified(3));
        repo.profiles.get(0).onResult(http(502, "CARD_RESPONSE_INVALID", -1));
        assertEquals(1, invalid.size());
        assertNull(gate.profile());
    }

    @Test
    public void profileNetworkError_staysVerified_reloadWithoutReverify() {
        gate.verify("1234".toCharArray());
        repo.verifies.get(0).onResult(verified(3));
        repo.profiles.get(0).onResult(Result.fail(Result.NETWORK, "Mất mạng"));
        assertEquals(Phase.VERIFIED, gate.phase());
        assertNull(gate.profile());
        assertTrue(gate.loadProfile());
        repo.profiles.get(1).onResult(Result.ok(prof("2004-05-06")));
        assertEquals(Phase.UNLOCKED, gate.phase());
        assertEquals(1, repo.verifies.size());
    }

    @Test
    public void concurrentVerify_ignored() {
        assertTrue(gate.verify("1234".toCharArray()));
        assertFalse(gate.verify("1234".toCharArray()));
        assertEquals(1, repo.verifies.size());
    }

    @Test
    public void eject_or_sessionChange_wipesProfile_andIgnoresLateCallback() {
        unlock();
        assertNotNull(gate.profile());
        gate.bind(null, null); // Eject / phiên đóng (ViewModel.syncRemote)
        assertEquals(Phase.LOCKED, gate.phase());
        assertNull(gate.profile());

        gate.bind("s-2", status(ChipStatus.ACTIVE, 3));
        gate.verify("1234".toCharArray());
        gate.reset(); // rút thẻ khi đang xác thực
        repo.verifies.get(1).onResult(verified(3));
        assertEquals(Phase.LOCKED, gate.phase());
        assertEquals(1, repo.profiles.size());
    }

    @Test
    public void refreshSameSession_keepsUnlocked() {
        unlock();
        gate.bind(SID, status(ChipStatus.ACTIVE, 3));
        assertEquals(Phase.UNLOCKED, gate.phase());
        assertNotNull(gate.profile());
    }

    @Test
    public void noRepository_unavailable() {
        CardPinGate g = new CardPinGate(null);
        g.bind(SID, status(ChipStatus.ACTIVE, 3));
        assertEquals(Phase.UNAVAILABLE, g.phase());
        assertFalse(g.verify("1234".toCharArray()));
        assertNull(g.profile());
    }

    @Test
    public void toString_redacted() {
        assertFalse(prof("2004-05-06").toString().contains("PCSC-TEST-01"));
    }
}
