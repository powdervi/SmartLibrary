package com.smartlibrary.app.viewmodel;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.smartlibrary.app.model.ChipStatus;
import com.smartlibrary.app.model.ProtectedProfile;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.repository.CardPinRepository;
import com.smartlibrary.app.repository.RepoCallback;
import com.smartlibrary.app.viewmodel.CardPinGate.Phase;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** Cổng PIN → hồ sơ bảo vệ (repository giả; không phải hợp đồng REST). */
public class CardPinGateTest {
    private static final String SID = "s-1";

    static final class FakeRepo implements CardPinRepository {
        final List<String> calls = new ArrayList<>();
        final List<char[]> pins = new ArrayList<>();
        final List<RepoCallback<Void>> verifies = new ArrayList<>();
        final List<RepoCallback<ProtectedProfile>> profiles = new ArrayList<>();

        @Override public void verifyPin(String sessionId, char[] pin, RepoCallback<Void> cb) {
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
        return new ChipStatus("0102030405060708", state, pin, 5, "2026-12-03T09:00:00Z", 41L, 2L);
    }

    private static ProtectedProfile prof() {
        return new ProtectedProfile("DEV0001", "Sinh Vien Thu Nghiem", "2004-05-06", "CNTT-DEMO", "2028-12-31");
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

    @Test
    public void beforeVerify_noProtectedData() {
        assertEquals(Phase.LOCKED, gate.phase());
        assertNull(gate.profile());
        assertEquals(3, gate.triesLeft());
        assertTrue(repo.calls.isEmpty());
    }

    @Test
    public void verifyOk_thenLoadsProfile_unlocked() {
        assertTrue(gate.verify("1234".toCharArray()));
        assertEquals(Phase.VERIFYING, gate.phase());
        assertNull(gate.profile());
        repo.verifies.get(0).onResult(Result.ok(null));
        assertEquals(Phase.LOADING_PROFILE, gate.phase());
        assertNull(gate.profile());
        repo.profiles.get(0).onResult(Result.ok(prof()));
        assertEquals(Phase.UNLOCKED, gate.phase());
        assertEquals("DEV0001", gate.profile().studentCode);
        assertEquals("[VERIFY " + SID + ", PROFILE " + SID + "]", repo.calls.toString());
    }

    @Test
    public void callerPinArray_isWiped() {
        char[] pin = "123456".toCharArray();
        gate.verify(pin);
        for (char c : pin) assertEquals('\0', c);
        assertEquals("123456", new String(repo.pins.get(0))); // repository nhận bản sao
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
    public void wrongPin_staysLocked_withTries_noAutoRetry() {
        gate.verify("1111".toCharArray());
        repo.verifies.get(0).onResult(Result.fail(Result.WRONG_PIN, "Sai PIN", 2));
        assertEquals(Phase.LOCKED, gate.phase());
        assertEquals(2, gate.triesLeft());
        assertNull(gate.profile());
        assertEquals(1, repo.verifies.size());
        assertTrue(invalid.isEmpty());
    }

    @Test
    public void wrongPin_lastTry_blocked() {
        gate.verify("1111".toCharArray());
        repo.verifies.get(0).onResult(Result.fail(Result.WRONG_PIN, "Sai PIN", 0));
        assertEquals(Phase.BLOCKED, gate.phase());
        assertFalse(gate.verify("1234".toCharArray()));
    }

    @Test
    public void blockedCard_fromStatus_cannotVerify() {
        gate.bind("s-2", status(ChipStatus.PIN_BLOCKED, 0));
        assertEquals(Phase.BLOCKED, gate.phase());
        assertFalse(gate.verify("1234".toCharArray()));
        assertTrue(repo.calls.isEmpty());
    }

    @Test
    public void concurrentVerify_ignored() {
        assertTrue(gate.verify("1234".toCharArray()));
        assertFalse(gate.verify("1234".toCharArray()));
        assertEquals(1, repo.verifies.size());
    }

    @Test
    public void sessionChange_wipesProfile_andIgnoresLateCallback() {
        gate.verify("1234".toCharArray());
        repo.verifies.get(0).onResult(Result.ok(null));
        repo.profiles.get(0).onResult(Result.ok(prof()));
        assertNotNull(gate.profile());
        gate.bind("s-2", status(ChipStatus.ACTIVE, 3));
        assertEquals(Phase.LOCKED, gate.phase());
        assertNull(gate.profile());

        gate.verify("1234".toCharArray());
        gate.reset(); // rút thẻ khi đang xác thực
        repo.verifies.get(1).onResult(Result.ok(null));
        assertEquals(Phase.LOCKED, gate.phase());
        assertEquals(1, repo.profiles.size());
    }

    @Test
    public void refreshSameSession_keepsUnlocked() {
        gate.verify("1234".toCharArray());
        repo.verifies.get(0).onResult(Result.ok(null));
        repo.profiles.get(0).onResult(Result.ok(prof()));
        gate.bind(SID, status(ChipStatus.ACTIVE, 3));
        assertEquals(Phase.UNLOCKED, gate.phase());
        assertNotNull(gate.profile());
    }

    @Test
    public void sessionNotFound_onVerify_reportsInvalid() {
        gate.verify("1234".toCharArray());
        repo.verifies.get(0).onResult(Result.httpFail(404, "CARD_SESSION_NOT_FOUND", "Phiên hết hạn", null));
        assertEquals(1, invalid.size());
        assertNull(gate.profile());
    }

    @Test
    public void profileNetworkError_staysVerified_canReload() {
        gate.verify("1234".toCharArray());
        repo.verifies.get(0).onResult(Result.ok(null));
        repo.profiles.get(0).onResult(Result.fail(Result.NETWORK, "Mất mạng"));
        assertEquals(Phase.VERIFIED, gate.phase());
        assertNull(gate.profile());
        assertTrue(gate.loadProfile());
        repo.profiles.get(1).onResult(Result.ok(prof()));
        assertEquals(Phase.UNLOCKED, gate.phase());
        assertEquals(1, repo.verifies.size()); // không gửi lại VERIFY_PIN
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
        assertFalse(prof().toString().contains("DEV0001"));
    }
}
