package com.smartlibrary.app.repository.remote;

import static com.smartlibrary.app.repository.remote.BackendJson.error;
import static com.smartlibrary.app.repository.remote.BackendJson.json;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.smartlibrary.app.model.CardSession;
import com.smartlibrary.app.model.ChipStatus;
import com.smartlibrary.app.model.PinChange;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.VirtualReader;
import com.smartlibrary.app.network.ApiClient;
import com.smartlibrary.app.network.ApiService;
import com.smartlibrary.app.network.CredentialStore;
import com.smartlibrary.app.repository.CardPinChangeRepository;
import com.smartlibrary.app.repository.CardSessionRepository;
import com.smartlibrary.app.repository.RepoCallback;
import com.smartlibrary.app.repository.RepositoryProvider;
import com.smartlibrary.app.viewmodel.CardSessionLifecycle;
import com.smartlibrary.app.viewmodel.ChangePinFlow;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okhttp3.mockwebserver.SocketPolicy;

/**
 * M3-PIN — Mock HTTP test (MockWebServer; KHÔNG phải Backend thật/JCIDE) cho Đổi PIN: {@link CardSessionLifecycle} +
 * {@link ChangePinFlow} trên {@code RemoteCardSessionRepository}/{@code RemoteCardPinRepository} thật. JSON theo
 * Backend M3-PIN-B1 ({@code ChangePinResponse}, {@code ErrorCode}). PIN là giá trị giả lập.
 */
public class ChangePinMockHttpTest {
    private static final String ADMIN_AUTH = CredentialStore.basic("demo-admin", "pw");
    private static final String READER = "JAVACOS Virtual Contact Reader 0";
    private static final String SID = "6b1f2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d";
    private static final String UID = "0A0B0C0D0E0F1011";
    private static final String OLD = "1357", NEW = "864209";

    private static String status(String uid, String state, int tries, Long cardId) {
        return "{\"cardUid\":\"" + uid + "\",\"appletState\":\"" + state + "\",\"pinTriesLeft\":" + tries
                + ",\"pukTriesLeft\":5,\"readAt\":\"2026-12-04T09:00:00Z\",\"cardId\":" + cardId + ",\"studentId\":6}";
    }

    private static final String ACTIVE = status(UID, "ACTIVE", 3, 7L);
    private static final String OPEN_201 = "{\"data\":{\"sessionId\":\"" + SID + "\",\"readerName\":\"" + READER
            + "\",\"connectionStatus\":\"CONNECTED\",\"idleExpiresAt\":\"2026-12-04T09:02:00Z\",\"status\":" + ACTIVE + "}}";
    private static final String CHANGED_200 = "{\"data\":{\"changed\":true,\"cardUid\":\"" + UID + "\",\"cardId\":7,"
            + "\"appletState\":\"ACTIVE\",\"pinTriesLeft\":3,\"pinVerified\":true,\"changedAt\":\"2026-12-04T09:01:00Z\"}}";

    private MockWebServer server;
    private final LinkedBlockingQueue<Runnable> main = new LinkedBlockingQueue<>();
    private CardSessionLifecycle life;
    private CardPinChangeRepository pins;
    private final AtomicInteger sessionRejected = new AtomicInteger();

    private <T> RepoCallback<T> onMain(RepoCallback<T> cb) { return r -> main.add(() -> cb.onResult(r)); }

    @Before
    public void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        CredentialStore store = new CredentialStore();
        store.set(ADMIN_AUTH);
        ApiService api = ApiClient.create(server.url("/").toString(), store);
        RemoteCalls calls = new RemoteCalls(sessionRejected::incrementAndGet);
        RemoteCardSessionRepository sessions = new RemoteCardSessionRepository(api, calls, store);
        RemoteCardPinRepository remotePins = new RemoteCardPinRepository(api, calls);
        life = new CardSessionLifecycle(new CardSessionRepository() {
            @Override public void readers(RepoCallback<List<VirtualReader>> cb) { sessions.readers(onMain(cb)); }

            @Override public void open(String readerName, RepoCallback<CardSession> cb) { sessions.open(readerName, onMain(cb)); }

            @Override public void status(String sessionId, RepoCallback<ChipStatus> cb) { sessions.status(sessionId, onMain(cb)); }

            @Override public void close(String sessionId, RepoCallback<Void> cb) { sessions.close(sessionId, onMain(cb)); }
        });
        pins = (sid, o, n, cb) -> remotePins.changePin(sid, o, n, onMain(cb));
    }

    @After
    public void tearDown() throws IOException { server.shutdown(); }

    private void pump() throws InterruptedException {
        Runnable r;
        while ((r = main.poll(1500, TimeUnit.MILLISECONDS)) != null) r.run();
    }

    private RecordedRequest take() throws InterruptedException {
        RecordedRequest r = server.takeRequest(5, TimeUnit.SECONDS);
        if (r == null) throw new AssertionError("Không có request");
        return r;
    }

    /** Insert (POST /card-sessions 201 ACTIVE) → flow EDITING. */
    private ChangePinFlow insertAndOpen() throws Exception {
        server.enqueue(json(201, OPEN_201));
        assertTrue(life.open(READER));
        pump();
        assertEquals("POST /api/v1/card-sessions", line(take()));
        ChangePinFlow f = new ChangePinFlow(life, pins);
        f.setListener(new ChangePinFlow.Listener() {
            @Override public void onChanged() {}

            @Override public void onSessionInvalid(Result<?> r) { life.abandon(r); }
        });
        assertEquals(ChangePinFlow.State.EDITING, f.state());
        return f;
    }

    private static String line(RecordedRequest r) { return r.getMethod() + " " + r.getPath(); }

    private boolean submit(ChangePinFlow f) { return f.submit(OLD.toCharArray(), NEW.toCharArray(), NEW.toCharArray()); }

    @Test
    public void success_getStatusThenOnePost_exactBody_basicAuth() throws Exception {
        ChangePinFlow f = insertAndOpen();
        server.enqueue(json(200, "{\"data\":" + ACTIVE + "}"));
        server.enqueue(json(200, CHANGED_200));
        assertTrue(submit(f));
        pump();
        assertEquals(ChangePinFlow.State.SUCCEEDED, f.state());
        PinChange r = f.result();
        assertNotNull(r);
        assertEquals(UID, r.cardUid);
        assertEquals(Long.valueOf(7), r.cardId);
        assertEquals("ACTIVE", r.appletState);
        assertEquals(3, r.pinTriesLeft);
        assertTrue(r.pinVerified);

        assertEquals("GET /api/v1/card-sessions/" + SID + "/status", line(take()));
        RecordedRequest post = take();
        assertEquals("POST /api/v1/card-sessions/" + SID + "/change-pin", line(post));
        assertEquals(ADMIN_AUTH, post.getHeader("Authorization"));
        assertEquals("{\"oldPin\":\"" + OLD + "\",\"newPin\":\"" + NEW + "\"}", post.getBody().readUtf8());
        assertEquals(3, server.getRequestCount());
        assertEquals(1, f.posts());
    }

    @Test
    public void wrongOldPin422_triesLeftFromDetails_noRetry() throws Exception {
        ChangePinFlow f = insertAndOpen();
        server.enqueue(json(200, "{\"data\":" + ACTIVE + "}"));
        server.enqueue(json(422, "{\"error\":{\"code\":\"CARD_PIN_INCORRECT\",\"message\":\"Card PIN is incorrect\","
                + "\"requestId\":\"r1\",\"details\":{\"pinTriesLeft\":2}}}"));
        assertTrue(submit(f));
        pump();
        assertEquals(ChangePinFlow.State.WRONG_PIN, f.state());
        assertEquals(2, f.triesLeft());
        assertTrue(f.message().contains("Còn 2 lần thử"));
        assertEquals(3, server.getRequestCount());
        assertFalse(f.message().contains(OLD));
    }

    @Test
    public void unknown502_sessionClosed_onlyDeleteFollows_neverSecondChangePin() throws Exception {
        ChangePinFlow f = insertAndOpen();
        server.enqueue(json(200, "{\"data\":" + ACTIVE + "}"));
        server.enqueue(json(502, "{\"error\":{\"code\":\"CARD_PIN_CHANGE_UNKNOWN\",\"message\":\"unknown\",\"requestId\":\"r2\","
                + "\"details\":{\"outcome\":\"UNKNOWN\",\"cardUid\":\"" + UID + "\",\"cardId\":7}}}"));
        server.enqueue(json(404, error("CARD_SESSION_NOT_FOUND", "gone"))); // DELETE best-effort
        assertTrue(submit(f));
        pump();
        assertEquals(ChangePinFlow.State.UNKNOWN, f.state());
        take();
        assertEquals("POST /api/v1/card-sessions/" + SID + "/change-pin", line(take()));
        assertEquals("DELETE /api/v1/card-sessions/" + SID, line(take()));
        assertEquals(4, server.getRequestCount());
        assertEquals(CardSessionLifecycle.Phase.FAILED, life.phase());
        assertFalse(submit(f));
        pump();
        assertEquals(4, server.getRequestCount());
    }

    @Test
    public void sessionExpired404AtCheck_noChangePinSent() throws Exception {
        ChangePinFlow f = insertAndOpen();
        server.enqueue(json(404, error("CARD_SESSION_NOT_FOUND", "Card session not found")));
        assertTrue(submit(f));
        pump();
        assertEquals(ChangePinFlow.State.SESSION_LOST, f.state());
        assertEquals("GET /api/v1/card-sessions/" + SID + "/status", line(take()));
        assertEquals(2, server.getRequestCount()); // POST mở phiên + GET; KHÔNG có change-pin
    }

    @Test
    public void differentCardAtCheck_noChangePinSent() throws Exception {
        ChangePinFlow f = insertAndOpen();
        server.enqueue(json(200, "{\"data\":" + status("FFEEDDCCBBAA0099", "ACTIVE", 3, 8L) + "}"));
        assertTrue(submit(f));
        pump();
        assertEquals(ChangePinFlow.State.CARD_CHANGED, f.state());
        assertEquals(2, server.getRequestCount());
    }

    @Test
    public void connectionDropAfterPost_isNotRetriedByOkHttp_unknown() throws Exception {
        ChangePinFlow f = insertAndOpen();
        server.enqueue(json(200, "{\"data\":" + ACTIVE + "}"));
        server.enqueue(json(200, CHANGED_200).setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST));
        server.enqueue(json(200, CHANGED_200)); // không được dùng
        assertTrue(submit(f));
        pump();
        assertEquals(ChangePinFlow.State.UNKNOWN, f.state());
        assertEquals(3, server.getRequestCount()); // đúng 1 POST change-pin
    }

    @Test
    public void doubleTap_onePostOnly() throws Exception {
        ChangePinFlow f = insertAndOpen();
        server.enqueue(json(200, "{\"data\":" + ACTIVE + "}"));
        server.enqueue(json(200, CHANGED_200));
        assertTrue(submit(f));
        assertFalse(submit(f));
        assertFalse(submit(f));
        pump();
        assertFalse(submit(f));
        pump();
        assertEquals(3, server.getRequestCount());
        assertEquals(1, f.posts());
    }

    @Test
    public void newErrorCodes_haveVietnameseMessages() {
        for (String code : new String[]{"CARD_NOT_REGISTERED", "CARD_NOT_ACTIVE", "CARD_PIN_CHANGE_UNKNOWN"}) {
            String m = RemoteCalls.message(code.equals("CARD_PIN_CHANGE_UNKNOWN") ? 502 : 409, code, "x", "r");
            assertFalse(code, m.startsWith("Dữ liệu xung đột") || m.startsWith("Máy chủ gặp lỗi"));
        }
        assertTrue(RemoteCalls.message(502, "CARD_PIN_CHANGE_UNKNOWN", null, null).contains("Chưa thể xác định PIN đã đổi hay chưa"));
    }

    /** Remote mode: Đổi PIN luôn là REST thật, không phải MockCardRepository. */
    @Test
    public void remoteMode_usesRealRestRepository_notMock() {
        CardPinChangeRepository r = RepositoryProvider.cardPinChange();
        assertNotNull(r);
        assertTrue(r instanceof RemoteCardPinRepository);
        assertTrue(RepositoryProvider.isRemoteCardSession());
    }
}
