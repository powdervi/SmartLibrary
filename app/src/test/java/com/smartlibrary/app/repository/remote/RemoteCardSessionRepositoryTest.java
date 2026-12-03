package com.smartlibrary.app.repository.remote;

import static com.smartlibrary.app.repository.remote.BackendJson.error;
import static com.smartlibrary.app.repository.remote.BackendJson.json;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.smartlibrary.app.model.CardSession;
import com.smartlibrary.app.model.ChipStatus;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.VirtualReader;
import com.smartlibrary.app.network.ApiClient;
import com.smartlibrary.app.network.CredentialStore;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

/**
 * Mock HTTP test (MockWebServer) cho Card Session — JSON lấy từ REST_API_CONTRACT_CURRENT §5 của Backend
 * (mẫu chạy thật 03/12). KHÔNG phải kiểm thử với Backend thật.
 */
public class RemoteCardSessionRepositoryTest {
    private static final String ADMIN_AUTH = CredentialStore.basic("demo-admin", "pw");
    private static final String SID = "5b9acce8-4fe7-4f34-b45a-141605d6404e";
    private static final String READER = "JAVACOS Virtual Contact Reader 0";
    static final String READERS = "{\"data\":[{\"name\":\"JAVACOS Virtual Contact Reader 0\",\"cardPresent\":true,\"configured\":true},"
            + "{\"name\":\"JAVACOS Virtual Contactless Reader 1\",\"cardPresent\":false,\"configured\":false}]}";
    static final String STATUS_BLANK = "{\"cardUid\":\"0000000000000000\",\"appletState\":\"BLANK\",\"pinTriesLeft\":3,\"pukTriesLeft\":5,"
            + "\"readAt\":\"2026-12-03T03:10:19.149655500Z\",\"cardId\":null,\"studentId\":null}";
    static final String SESSION_201 = "{\"data\":{\"sessionId\":\"" + SID + "\",\"readerName\":\"" + READER + "\","
            + "\"connectionStatus\":\"CONNECTED\",\"idleExpiresAt\":\"2026-12-03T03:10:23.149655500Z\",\"status\":" + STATUS_BLANK + "}}";
    static final String STATUS_ACTIVE = "{\"data\":{\"cardUid\":\"0102030405060708\",\"appletState\":\"ACTIVE\",\"pinTriesLeft\":2,"
            + "\"pukTriesLeft\":5,\"readAt\":\"2026-12-03T03:10:19.356376100Z\",\"cardId\":41,\"studentId\":1}}";

    private MockWebServer server;
    private CredentialStore store;
    private RemoteCardSessionRepository repo;
    private final AtomicInteger sessionRejected = new AtomicInteger();

    @Before
    public void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        store = new CredentialStore();
        store.set(ADMIN_AUTH);
        repo = new RemoteCardSessionRepository(ApiClient.create(server.url("/").toString(), store),
                new RemoteCalls(sessionRejected::incrementAndGet), store);
    }

    @After
    public void tearDown() throws IOException { server.shutdown(); }

    private RecordedRequest taken() throws InterruptedException {
        RecordedRequest r = server.takeRequest(5, TimeUnit.SECONDS);
        if (r == null) throw new AssertionError("Không có request");
        return r;
    }

    private Result<CardSession> open(String reader) throws InterruptedException {
        Await<CardSession> a = new Await<>();
        repo.open(reader, a);
        return a.get();
    }

    private Result<ChipStatus> status() throws InterruptedException {
        Await<ChipStatus> a = new Await<>();
        repo.status(SID, a);
        return a.get();
    }

    private Result<Void> close() throws InterruptedException {
        Await<Void> a = new Await<>();
        repo.close(SID, a);
        return a.get();
    }

    @Test
    public void readers_parsesList_withBasicAuth() throws Exception {
        server.enqueue(json(200, READERS));
        Await<List<VirtualReader>> a = new Await<>();
        repo.readers(a);
        Result<List<VirtualReader>> r = a.get();
        assertTrue(r.isOk());
        assertEquals(2, r.data.size());
        assertEquals(READER, r.data.get(0).name);
        assertTrue(r.data.get(0).cardPresent);
        assertTrue(r.data.get(0).configured);
        assertFalse(r.data.get(1).configured);
        RecordedRequest req = taken();
        assertEquals("GET", req.getMethod());
        assertEquals("/api/v1/virtual-readers", req.getPath());
        assertEquals(ADMIN_AUTH, req.getHeader("Authorization"));
    }

    @Test
    public void readers_pcscDisabled_isEmptyList() throws Exception {
        server.enqueue(json(200, "{\"data\":[]}"));
        Await<List<VirtualReader>> a = new Await<>();
        repo.readers(a);
        Result<List<VirtualReader>> r = a.get();
        assertTrue(r.isOk());
        assertTrue(r.data.isEmpty());
    }

    @Test
    public void open_201_parsesSessionAndChipStatus_sendsReaderNameOnly() throws Exception {
        server.enqueue(json(201, SESSION_201));
        Result<CardSession> r = open(READER);
        assertTrue(r.isOk());
        assertEquals(SID, r.data.sessionId);
        assertEquals(READER, r.data.readerName);
        assertEquals("CONNECTED", r.data.connectionStatus);
        assertEquals("2026-12-03T03:10:23.149655500Z", r.data.idleExpiresAt);
        assertEquals("0000000000000000", r.data.status.cardUid);
        assertEquals(ChipStatus.BLANK, r.data.status.appletState);
        assertTrue(r.data.status.isBlank());
        assertEquals(3, r.data.status.pinTriesLeft);
        assertEquals(5, r.data.status.pukTriesLeft);
        assertNull(r.data.status.cardId);
        assertNull(r.data.status.studentId);
        RecordedRequest req = taken();
        assertEquals("POST", req.getMethod());
        assertEquals("/api/v1/card-sessions", req.getPath());
        assertEquals("{\"readerName\":\"" + READER + "\"}", req.getBody().readUtf8());
        assertEquals(ADMIN_AUTH, req.getHeader("Authorization"));
    }

    @Test
    public void open_withoutReader_sendsEmptyObject() throws Exception {
        server.enqueue(json(201, SESSION_201));
        assertTrue(open(null).isOk());
        assertEquals("{}", taken().getBody().readUtf8());
    }

    @Test
    public void open_409_readerBusy() throws Exception {
        server.enqueue(json(409, error("CARD_READER_BUSY", "Card reader is busy, try again")));
        Result<CardSession> r = open(READER);
        assertFalse(r.isOk());
        assertEquals("CARD_READER_BUSY", r.code);
        assertEquals(409, r.httpStatus);
        assertTrue(r.message.contains("bận"));
        assertEquals(0, sessionRejected.get());
    }

    @Test
    public void open_409_cardNotPresent() throws Exception {
        server.enqueue(json(409, error("CARD_NOT_PRESENT", "No card in the reader")));
        Result<CardSession> r = open(READER);
        assertEquals("CARD_NOT_PRESENT", r.code);
        assertTrue(r.message.contains("Không có thẻ"));
    }

    @Test
    public void open_404_readerNotFound_and_503_unavailable() throws Exception {
        server.enqueue(json(404, error("CARD_READER_NOT_FOUND", "Card reader not found")));
        assertEquals("CARD_READER_NOT_FOUND", open("other").code);
        server.enqueue(json(503, error("CARD_READER_UNAVAILABLE", "Card reader is not available")));
        Result<CardSession> r = open(READER);
        assertEquals("CARD_READER_UNAVAILABLE", r.code);
        assertEquals(503, r.httpStatus);
    }

    @Test
    public void open_403_studentRole_isAccessDenied() throws Exception {
        server.enqueue(json(403, error("ACCESS_DENIED", "Access denied")));
        Result<CardSession> r = open(READER);
        assertEquals("ACCESS_DENIED", r.code);
        assertEquals(403, r.httpStatus);
        assertEquals(0, sessionRejected.get());
    }

    @Test
    public void open_missingSessionId_isBadResponse() throws Exception {
        server.enqueue(json(201, "{\"data\":{\"readerName\":\"x\",\"status\":" + STATUS_BLANK + "}}"));
        assertEquals(Result.BAD_RESPONSE, open(READER).code);
    }

    @Test
    public void status_parsesRegisteredCard_onSessionPath() throws Exception {
        server.enqueue(json(200, STATUS_ACTIVE));
        Result<ChipStatus> r = status();
        assertTrue(r.isOk());
        assertEquals("0102030405060708", r.data.cardUid);
        assertEquals(ChipStatus.ACTIVE, r.data.appletState);
        assertEquals(2, r.data.pinTriesLeft);
        assertEquals(Long.valueOf(41), r.data.cardId);
        assertEquals(Long.valueOf(1), r.data.studentId);
        RecordedRequest req = taken();
        assertEquals("GET", req.getMethod());
        assertEquals("/api/v1/card-sessions/" + SID + "/status", req.getPath());
    }

    @Test
    public void status_404_sessionExpired() throws Exception {
        server.enqueue(json(404, error("CARD_SESSION_NOT_FOUND", "Card session not found or expired")));
        Result<ChipStatus> r = status();
        assertEquals("CARD_SESSION_NOT_FOUND", r.code);
        assertEquals(404, r.httpStatus);
        assertTrue(r.message.contains("hết hạn"));
    }

    @Test
    public void status_401_expiresLoginSession() throws Exception {
        server.enqueue(BackendJson.unauthorized("ACCOUNT_LOCKED", "Account is locked"));
        assertEquals("ACCOUNT_LOCKED", status().code);
        assertEquals(1, sessionRejected.get());
    }

    @Test
    public void status_networkFailure() throws Exception {
        server.enqueue(new MockResponse().setSocketPolicy(okhttp3.mockwebserver.SocketPolicy.DISCONNECT_AT_START));
        assertEquals(Result.NETWORK, status().code);
    }

    @Test
    public void close_204_noBody() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(204));
        assertTrue(close().isOk());
        RecordedRequest req = taken();
        assertEquals("DELETE", req.getMethod());
        assertEquals("/api/v1/card-sessions/" + SID, req.getPath());
        assertEquals(ADMIN_AUTH, req.getHeader("Authorization"));
    }

    @Test
    public void close_capturesCredentialsAtCallTime_soLogoutRightAfterStillCloses() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(204));
        Await<Void> a = new Await<>();
        repo.close(SID, a);
        store.clear(); // đăng xuất ngay sau khi gửi lệnh đóng phiên
        assertTrue(a.get().isOk());
        assertEquals(ADMIN_AUTH, taken().getHeader("Authorization"));
    }

    @Test
    public void close_404_alreadyClosed() throws Exception {
        server.enqueue(json(404, error("CARD_SESSION_NOT_FOUND", "Card session not found or expired")));
        assertEquals("CARD_SESSION_NOT_FOUND", close().code);
    }

    @Test
    public void close_401_doesNotExpireLoginSession() throws Exception {
        server.enqueue(BackendJson.unauthorized("INVALID_CREDENTIALS", "Invalid username or password"));
        assertEquals(401, close().httpStatus);
        assertEquals(0, sessionRejected.get());
    }
}
