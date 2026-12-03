package com.smartlibrary.app.viewmodel;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.smartlibrary.app.model.CardSession;
import com.smartlibrary.app.model.ChipStatus;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.VirtualReader;
import com.smartlibrary.app.repository.CardSessionRepository;
import com.smartlibrary.app.repository.RepoCallback;
import com.smartlibrary.app.viewmodel.CardSessionLifecycle.Phase;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Vòng đời Card Session (unit test thuần, repository giả, callback do test điều khiển). */
public class CardSessionLifecycleTest {
    private static final String SID = "5b9acce8-4fe7-4f34-b45a-141605d6404e";
    private static final String READER = "JAVACOS Virtual Contact Reader 0";

    /** Repository giả: ghi lại lời gọi, giữ callback để test trả kết quả khi muốn. */
    static final class FakeRepo implements CardSessionRepository {
        final List<String> calls = new ArrayList<>();
        final List<RepoCallback<CardSession>> opens = new ArrayList<>();
        final List<RepoCallback<ChipStatus>> statuses = new ArrayList<>();
        final List<RepoCallback<Void>> closes = new ArrayList<>();

        @Override public void readers(RepoCallback<List<VirtualReader>> cb) { cb.onResult(Result.ok(Collections.emptyList())); }

        @Override public void open(String readerName, RepoCallback<CardSession> cb) { calls.add("POST " + readerName); opens.add(cb); }

        @Override public void status(String sessionId, RepoCallback<ChipStatus> cb) { calls.add("GET " + sessionId); statuses.add(cb); }

        @Override public void close(String sessionId, RepoCallback<Void> cb) { calls.add("DELETE " + sessionId); closes.add(cb); }
    }

    private FakeRepo repo;
    private CardSessionLifecycle life;
    private final List<String> notices = new ArrayList<>();

    private static ChipStatus chip(String state, int pin) {
        return new ChipStatus("0102030405060708", state, pin, 5, "2026-12-03T03:10:19Z", 41L, 1L);
    }

    private static CardSession session() {
        return new CardSession(SID, READER, "CONNECTED", "2026-12-03T03:10:23Z", chip(ChipStatus.ACTIVE, 3));
    }

    private static <T> Result<T> http(int status, String code) {
        return Result.httpFail(status, code, code, null);
    }

    @Before
    public void setUp() {
        repo = new FakeRepo();
        life = new CardSessionLifecycle(repo);
        life.setListener(new CardSessionLifecycle.Listener() {
            @Override public void onChanged() {}

            @Override public void onNotice(String message) { notices.add(message); }
        });
    }

    private void connect() {
        assertTrue(life.open(READER));
        repo.opens.get(repo.opens.size() - 1).onResult(Result.ok(session()));
        assertEquals(Phase.CONNECTED, life.phase());
    }

    @Test
    public void open_success_storesSessionId() {
        assertTrue(life.open(READER));
        assertEquals(Phase.OPENING, life.phase());
        assertTrue(life.holdsReader());
        repo.opens.get(0).onResult(Result.ok(session()));
        assertEquals(Phase.CONNECTED, life.phase());
        assertNotNull(life.session());
        assertEquals(SID, life.session().sessionId);
        assertEquals("[POST " + READER + "]", repo.calls.toString());
    }

    @Test
    public void open_twice_sendsOnlyOneRequest() {
        assertTrue(life.open(READER));
        assertFalse(life.open(READER));
        connect_after_first();
        assertFalse(life.open(READER));
        assertEquals(1, repo.opens.size());
    }

    private void connect_after_first() { repo.opens.get(0).onResult(Result.ok(session())); }

    @Test
    public void open_failure_readerBusy_isFailed_noSession() {
        life.open(READER);
        repo.opens.get(0).onResult(http(409, "CARD_READER_BUSY"));
        assertEquals(Phase.FAILED, life.phase());
        assertEquals("CARD_READER_BUSY", life.errorCode());
        assertNull(life.session());
        assertFalse(life.holdsReader());
        assertTrue(life.open(READER)); // thử lại được
    }

    @Test
    public void ejectWhileOpening_deletesLateSession() {
        life.open(READER);
        life.close();
        assertEquals(Phase.CLOSED, life.phase());
        repo.opens.get(0).onResult(Result.ok(session()));
        assertEquals(Phase.CLOSED, life.phase());
        assertNull(life.session());
        assertEquals("[POST " + READER + ", DELETE " + SID + "]", repo.calls.toString());
    }

    @Test
    public void eject_callsDelete_thenClosed() {
        connect();
        life.close();
        assertEquals(Phase.CLOSING, life.phase());
        assertNull(life.session());
        repo.closes.get(0).onResult(Result.ok(null));
        assertEquals(Phase.CLOSED, life.phase());
        assertTrue(notices.isEmpty());
        assertTrue(repo.calls.contains("DELETE " + SID));
    }

    @Test
    public void eject_404_alreadyExpired_isSilent() {
        connect();
        life.close();
        repo.closes.get(0).onResult(http(404, "CARD_SESSION_NOT_FOUND"));
        assertEquals(Phase.CLOSED, life.phase());
        assertTrue(notices.isEmpty());
    }

    @Test
    public void eject_networkError_closesLocally_andWarns() {
        connect();
        life.close();
        repo.closes.get(0).onResult(Result.fail(Result.NETWORK, "mất mạng"));
        assertEquals(Phase.CLOSED, life.phase());
        assertEquals(1, notices.size());
        assertTrue(notices.get(0).contains("2 phút"));
    }

    @Test
    public void refresh_updatesStatus_andIgnoresConcurrentRefresh() {
        connect();
        assertTrue(life.refresh());
        assertFalse(life.refresh());
        assertTrue(life.isRefreshing());
        repo.statuses.get(0).onResult(Result.ok(chip(ChipStatus.PIN_BLOCKED, 0)));
        assertFalse(life.isRefreshing());
        assertEquals(ChipStatus.PIN_BLOCKED, life.session().status.appletState);
        assertEquals(SID, life.session().sessionId);
        assertEquals(1, repo.statuses.size());
    }

    @Test
    public void refresh_404_sessionExpired_dropsSession() {
        connect();
        life.refresh();
        repo.statuses.get(0).onResult(http(404, "CARD_SESSION_NOT_FOUND"));
        assertEquals(Phase.FAILED, life.phase());
        assertEquals("CARD_SESSION_NOT_FOUND", life.errorCode());
        assertNull(life.session());
        assertFalse(life.holdsReader());
    }

    @Test
    public void refresh_cardSwapped_or_transportError_dropsSession() {
        connect();
        life.refresh();
        repo.statuses.get(0).onResult(http(409, "CARD_MISMATCH"));
        assertEquals(Phase.FAILED, life.phase());
        connect();
        life.refresh();
        repo.statuses.get(1).onResult(http(504, "CARD_TIMEOUT"));
        assertEquals(Phase.FAILED, life.phase());
    }

    @Test
    public void refresh_networkOrBusy_keepsSession_andNotifies() {
        connect();
        life.refresh();
        repo.statuses.get(0).onResult(Result.fail(Result.NETWORK, "mất mạng"));
        assertEquals(Phase.CONNECTED, life.phase());
        assertNotNull(life.session());
        life.refresh();
        repo.statuses.get(1).onResult(http(409, "CARD_READER_BUSY"));
        assertEquals(Phase.CONNECTED, life.phase());
        assertEquals(2, notices.size());
    }

    @Test
    public void refresh_401_or_403_dropsSession() {
        connect();
        life.refresh();
        repo.statuses.get(0).onResult(http(401, "ACCOUNT_LOCKED"));
        assertEquals(Phase.FAILED, life.phase());
        connect();
        life.refresh();
        repo.statuses.get(1).onResult(http(403, "ACCESS_DENIED"));
        assertEquals(Phase.FAILED, life.phase());
    }

    @Test
    public void lateStatusAfterEject_isIgnored() {
        connect();
        life.refresh();
        life.close();
        repo.statuses.get(0).onResult(Result.ok(chip(ChipStatus.ACTIVE, 3)));
        assertEquals(Phase.CLOSING, life.phase());
        assertNull(life.session());
    }

    @Test
    public void release_deletesBestEffort_andResets() {
        connect();
        life.release();
        assertEquals(Phase.IDLE, life.phase());
        assertNull(life.session());
        assertTrue(repo.calls.contains("DELETE " + SID));
    }

    @Test
    public void release_withoutSession_sendsNothing() {
        life.release();
        assertTrue(repo.calls.isEmpty());
    }

    @Test
    public void dropLocal_afterLoginExpired_sendsNoDelete() {
        connect();
        life.dropLocal();
        assertEquals(Phase.IDLE, life.phase());
        assertFalse(repo.calls.contains("DELETE " + SID));
    }

    @Test
    public void abandon_failsWithError_andDeletesBestEffort() {
        connect();
        life.abandon(http(502, "CARD_RESPONSE_INVALID"));
        assertEquals(Phase.FAILED, life.phase());
        assertEquals("CARD_RESPONSE_INVALID", life.errorCode());
        assertNull(life.session());
        assertFalse(life.holdsReader());
        assertTrue(repo.calls.contains("DELETE " + SID));
        repo.closes.get(0).onResult(http(404, "CARD_SESSION_NOT_FOUND")); // phiên đã mất: bỏ qua
        assertEquals(Phase.FAILED, life.phase());
        assertTrue(notices.isEmpty());
    }

    @Test
    public void invalidatesSession_rules() {
        assertFalse(CardSessionLifecycle.invalidatesSession(Result.fail(Result.NETWORK, "x")));
        assertFalse(CardSessionLifecycle.invalidatesSession(Result.fail(Result.BAD_RESPONSE, "x")));
        assertFalse(CardSessionLifecycle.invalidatesSession(http(409, "CARD_READER_BUSY")));
        assertTrue(CardSessionLifecycle.invalidatesSession(http(404, "CARD_SESSION_NOT_FOUND")));
        assertTrue(CardSessionLifecycle.invalidatesSession(http(502, "CARD_COMMUNICATION_FAILED")));
    }
}
