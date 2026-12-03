package com.smartlibrary.app.repository.remote;

import static com.smartlibrary.app.repository.remote.BackendJson.error;
import static com.smartlibrary.app.repository.remote.BackendJson.json;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.smartlibrary.app.model.CardSession;
import com.smartlibrary.app.model.ChipStatus;
import com.smartlibrary.app.model.IssuedCard;
import com.smartlibrary.app.model.VirtualReader;
import com.smartlibrary.app.network.ApiClient;
import com.smartlibrary.app.network.CredentialStore;
import com.smartlibrary.app.repository.CardIssueRepository;
import com.smartlibrary.app.repository.CardSessionRepository;
import com.smartlibrary.app.repository.RepoCallback;
import com.smartlibrary.app.viewmodel.AfterIssueRefresh;
import com.smartlibrary.app.viewmodel.CardSessionLifecycle;
import com.smartlibrary.app.viewmodel.IssueFlow;
import com.smartlibrary.app.viewmodel.IssueFlowTestAccess;
import com.smartlibrary.app.viewmodel.IssueSessionGate;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okhttp3.mockwebserver.SocketPolicy;

/**
 * M2B.5 — Mock HTTP test (MockWebServer, KHÔNG phải Backend thật/JCIDE) cho bước Xác nhận + màn kết quả phát hành:
 * {@link CardSessionLifecycle} + {@link IssueSessionGate} + {@link IssueFlow} + {@link AfterIssueRefresh} trên
 * {@code RemoteCardSessionRepository}/{@code RemoteCardIssueRepository} thật. Callback OkHttp được dồn về một hàng
 * đợi chạy trên thread test (như main thread Android) để mô phỏng observer vẽ lại UI.
 */
public class IssueConfirmMockHttpTest {
    private static final String ADMIN_AUTH = CredentialStore.basic("demo-admin", "pw");
    private static final String READER = "JAVACOS Virtual Contact Reader 0";
    private static final String SID1 = "4f200b04-2767-49d1-977d-0a24fe83a7d3";
    private static final String SID2 = "dc414fd8-5111-4f70-bb99-00cedc4fa6a9";
    private static final String STATUS_BLANK = "{\"cardUid\":\"0000000000000000\",\"appletState\":\"BLANK\",\"pinTriesLeft\":3,"
            + "\"pukTriesLeft\":5,\"readAt\":\"2026-12-03T14:34:24Z\",\"cardId\":null,\"studentId\":null}";
    private static final String STATUS_ACTIVE = "{\"data\":{\"cardUid\":\"A1B2C3D4E5F60718\",\"appletState\":\"ACTIVE\","
            + "\"pinTriesLeft\":3,\"pukTriesLeft\":5,\"readAt\":\"2026-12-03T14:36:11Z\",\"cardId\":229,\"studentId\":14}}";

    private MockWebServer server;
    private final LinkedBlockingQueue<Runnable> main = new LinkedBlockingQueue<>();
    private CardSessionLifecycle life;
    private IssueSessionGate gate;
    private CardIssueRepository issues;
    private final AtomicInteger sessionRejected = new AtomicInteger();
    private final List<String> uiStates = new ArrayList<>();

    private static String session201(String sid) {
        return "{\"data\":{\"sessionId\":\"" + sid + "\",\"readerName\":\"" + READER + "\",\"connectionStatus\":\"CONNECTED\","
                + "\"idleExpiresAt\":\"2026-12-03T14:36:24Z\",\"status\":" + STATUS_BLANK + "}}";
    }

    private static MockResponse blankStatus() { return json(200, "{\"data\":" + STATUS_BLANK + "}"); }

    /** Callback → hàng đợi "main thread". */
    private <T> RepoCallback<T> onMain(RepoCallback<T> cb) { return r -> main.add(() -> cb.onResult(r)); }

    @Before
    public void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        CredentialStore store = new CredentialStore();
        store.set(ADMIN_AUTH);
        RemoteCalls calls = new RemoteCalls(sessionRejected::incrementAndGet);
        RemoteCardSessionRepository sessions = new RemoteCardSessionRepository(
                ApiClient.create(server.url("/").toString(), store), calls, store);
        RemoteCardIssueRepository remoteIssues = new RemoteCardIssueRepository(ApiClient.create(server.url("/").toString(), store), calls);
        CardSessionRepository mainSessions = new CardSessionRepository() {
            @Override public void readers(RepoCallback<List<VirtualReader>> cb) { sessions.readers(onMain(cb)); }

            @Override public void open(String readerName, RepoCallback<CardSession> cb) { sessions.open(readerName, onMain(cb)); }

            @Override public void status(String sessionId, RepoCallback<ChipStatus> cb) { sessions.status(sessionId, onMain(cb)); }

            @Override public void close(String sessionId, RepoCallback<Void> cb) { sessions.close(sessionId, onMain(cb)); }
        };
        issues = new CardIssueRepository() {
            @Override
            public void issue(String key, String sid, long studentId, char[] pin, char[] puk, String expiresOn, RepoCallback<IssuedCard> cb) {
                remoteIssues.issue(key, sid, studentId, pin, puk, expiresOn, onMain(cb));
            }

            @Override
            public void reconcile(long operationId, String sid, RepoCallback<IssuedCard> cb) {
                remoteIssues.reconcile(operationId, sid, onMain(cb));
            }
        };
        life = new CardSessionLifecycle(mainSessions);
        gate = new IssueSessionGate(life, READER, System::currentTimeMillis);
        // "stepConfirm": mỗi thay đổi phiên/gate → vẽ lại → autoCheck (tối đa một GET cho mỗi phiên)
        life.setListener(new CardSessionLifecycle.Listener() {
            @Override public void onChanged() { renderConfirm(); }

            @Override public void onNotice(String message) {}
        });
        gate.setListener(this::renderConfirm);
    }

    private void renderConfirm() {
        IssueSessionGate.State s = gate.state();
        if (uiStates.isEmpty() || !uiStates.get(uiStates.size() - 1).equals(s.name())) uiStates.add(s.name());
        if (s == IssueSessionGate.State.UNCHECKED) gate.autoCheck();
    }

    @After
    public void tearDown() throws IOException { server.shutdown(); }

    /** Chạy callback trên "main" tới khi yên lặng {@code quietMs}. */
    private void pump(long quietMs) throws InterruptedException {
        Runnable r;
        while ((r = main.poll(quietMs, TimeUnit.MILLISECONDS)) != null) r.run();
    }

    private RecordedRequest take() throws InterruptedException {
        RecordedRequest r = server.takeRequest(5, TimeUnit.SECONDS);
        if (r == null) throw new AssertionError("Không có request");
        return r;
    }

    private void openSession() throws InterruptedException {
        assertTrue(life.open(READER));
        pump(600);
    }

    @Test
    public void success_checksBlankOnce_issuesOnce_resultScreenRefreshesOnce_noLoop() throws Exception {
        server.enqueue(json(201, session201(SID1)));
        server.enqueue(blankStatus());
        server.enqueue(json(201, RemoteCardIssueRepositoryTest.ISSUE_201));
        for (int i = 0; i < 10; i++) server.enqueue(json(200, STATUS_ACTIVE)); // dư: nếu còn vòng lặp sẽ bị tiêu thụ

        IssueFlow flow = IssueFlowTestAccess.readyFlow(14L, SID1);
        openSession();
        assertEquals(IssueSessionGate.State.BLANK_OK, gate.state());
        assertTrue(gate.prepare(flow));
        assertTrue(flow.send(issues));

        // Màn kết quả: observer phiên → result() → renderSuccess() → guard → refreshStatus()
        AfterIssueRefresh guard = new AfterIssueRefresh();
        AtomicInteger renders = new AtomicInteger();
        Runnable renderSuccess = () -> {
            if (flow.state() != IssueFlow.State.SUCCEEDED) return;
            renders.incrementAndGet();
            if (guard.shouldRefresh(flow)) life.refresh();
        };
        flow.setListener(f -> renderSuccess.run());
        life.setListener(new CardSessionLifecycle.Listener() {
            @Override public void onChanged() { renderSuccess.run(); }

            @Override public void onNotice(String message) {}
        });
        pump(1500);

        assertEquals(IssueFlow.State.SUCCEEDED, flow.state());
        assertTrue(renders.get() >= 2);
        assertEquals("POST /api/v1/card-sessions", line(take()));
        assertEquals("GET /api/v1/card-sessions/" + SID1 + "/status", line(take()));
        RecordedRequest issue = take();
        assertEquals("POST /api/v1/cards/issue", line(issue));
        JsonObject body = JsonParser.parseString(issue.getBody().readUtf8()).getAsJsonObject();
        assertEquals(SID1, body.get("sessionId").getAsString());
        assertEquals(flow.idempotencyKey, body.get("idempotencyKey").getAsString());
        assertEquals("GET /api/v1/card-sessions/" + SID1 + "/status", line(take()));
        assertEquals("đúng 4 request: không còn vòng lặp GET_STATUS", 4, server.getRequestCount());
        assertEquals(ChipStatus.ACTIVE, life.session().status.appletState);
    }

    @Test
    public void expiredSession404_blocksIssue_reconnectNewSession_recheckBlank_thenIssueOnNewSessionSameKey() throws Exception {
        server.enqueue(json(201, session201(SID1)));
        server.enqueue(json(404, error("CARD_SESSION_NOT_FOUND", "Card session not found or expired")));
        server.enqueue(json(201, session201(SID2)));
        server.enqueue(blankStatus());
        server.enqueue(json(201, RemoteCardIssueRepositoryTest.ISSUE_201));

        IssueFlow flow = IssueFlowTestAccess.readyFlow(14L, SID1);
        String key = flow.idempotencyKey;
        openSession(); // POST + GET(404)
        assertEquals(IssueSessionGate.State.EXPIRED, gate.state());
        assertEquals("CARD_SESSION_NOT_FOUND", gate.sessionErrorCode());
        assertFalse(gate.prepare(flow)); // không gửi ISSUE trên phiên cũ
        assertEquals(2, server.getRequestCount());

        assertTrue(life.open(READER)); // người dùng bấm "Mở phiên mới"; app tự kiểm BLANK, KHÔNG tự gửi ISSUE
        pump(600);
        assertEquals(IssueSessionGate.State.BLANK_OK, gate.state());
        assertEquals(4, server.getRequestCount());
        assertEquals(IssueFlow.State.READY, flow.state());
        assertEquals(0, flow.sends());

        assertTrue(gate.prepare(flow)); // người dùng bấm Phát hành
        assertTrue(flow.send(issues));
        pump(600);
        assertEquals(IssueFlow.State.SUCCEEDED, flow.state());

        assertEquals("POST /api/v1/card-sessions", line(take()));
        assertEquals("GET /api/v1/card-sessions/" + SID1 + "/status", line(take()));
        assertEquals("POST /api/v1/card-sessions", line(take()));
        assertEquals("GET /api/v1/card-sessions/" + SID2 + "/status", line(take()));
        RecordedRequest issue = take();
        JsonObject body = JsonParser.parseString(issue.getBody().readUtf8()).getAsJsonObject();
        assertEquals(SID2, body.get("sessionId").getAsString());
        assertEquals(key, body.get("idempotencyKey").getAsString());
        assertEquals(5, server.getRequestCount());
    }

    @Test
    public void statusCardTimeout504_dropsSession_noIssue_reconnectRequired() throws Exception {
        server.enqueue(json(201, session201(SID1)));
        server.enqueue(json(504, error("CARD_TIMEOUT", "Card did not respond in time")));
        server.enqueue(json(201, session201(SID2)));
        server.enqueue(blankStatus());

        IssueFlow flow = IssueFlowTestAccess.readyFlow(14L, SID1);
        openSession();
        assertEquals(IssueSessionGate.State.EXPIRED, gate.state());
        assertEquals("CARD_TIMEOUT", gate.sessionErrorCode());
        assertFalse(gate.prepare(flow));
        pump(800);
        assertEquals(2, server.getRequestCount()); // không gửi gì thêm, không ISSUE

        assertTrue(life.open(READER));
        pump(600);
        assertEquals(IssueSessionGate.State.BLANK_OK, gate.state());
        assertTrue(gate.prepare(flow));
        assertEquals(SID2, flow.sessionId());
        assertEquals(0, flow.sends());
        assertEquals(4, server.getRequestCount());
    }

    /**
     * Mất kết nối khi GET status: OkHttp tự thử lại GET ở tầng transport (idempotent, chỉ đọc). ISSUE không bị thử lại
     * ngầm ({@code IssueBody.isOneShot()} — xem RemoteCardIssueRepositoryTest). Mất kết nối hẳn → UNAVAILABLE, giữ phiên.
     */
    @Test
    public void statusNetworkFailure_unavailable_sessionKept_noIssue() throws Exception {
        server.enqueue(json(201, session201(SID1)));
        for (int i = 0; i < 6; i++) server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST));

        IssueFlow flow = IssueFlowTestAccess.readyFlow(14L, SID1);
        openSession();
        pump(800);
        assertEquals(IssueSessionGate.State.UNAVAILABLE, gate.state());
        assertEquals(CardSessionLifecycle.Phase.CONNECTED, life.phase());
        assertFalse(gate.prepare(flow));
        for (int i = 0; i < server.getRequestCount(); i++) {
            RecordedRequest r = take();
            assertFalse("không có ISSUE", r.getPath().endsWith("/cards/issue"));
        }
        assertEquals(0, flow.sends());
    }

    @Test
    public void cardNoLongerBlank_stopsWithoutIssue() throws Exception {
        server.enqueue(json(201, session201(SID1)));
        server.enqueue(json(200, STATUS_ACTIVE));

        IssueFlow flow = IssueFlowTestAccess.readyFlow(14L, SID1);
        openSession();
        assertEquals(IssueSessionGate.State.NOT_BLANK, gate.state());
        assertEquals(ChipStatus.ACTIVE, gate.observedState());
        assertFalse(gate.prepare(flow));
        pump(800);
        assertEquals(2, server.getRequestCount());
    }

    @Test
    public void readerBusy_onOpen_reported_noIssue() throws Exception {
        server.enqueue(json(409, error("CARD_READER_BUSY", "Card reader is busy, try again")));
        openSession();
        assertEquals(IssueSessionGate.State.READER_BUSY, gate.state());
        assertNull(gate.verifiedSessionId());
        assertEquals(1, server.getRequestCount());
    }

    private static String line(RecordedRequest r) { return r.getMethod() + " " + r.getPath(); }
}
