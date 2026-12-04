package com.smartlibrary.app.repository.remote;

import static com.smartlibrary.app.repository.remote.BackendJson.error;
import static com.smartlibrary.app.repository.remote.BackendJson.json;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.smartlibrary.app.model.CardSession;
import com.smartlibrary.app.model.CardWriteResult;
import com.smartlibrary.app.model.ChipStatus;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.VirtualReader;
import com.smartlibrary.app.network.ApiClient;
import com.smartlibrary.app.network.ApiService;
import com.smartlibrary.app.network.CredentialStore;
import com.smartlibrary.app.repository.CardDataRepository;
import com.smartlibrary.app.repository.CardSessionRepository;
import com.smartlibrary.app.repository.RepoCallback;
import com.smartlibrary.app.repository.RepositoryProvider;
import com.smartlibrary.app.viewmodel.CardSessionLifecycle;
import com.smartlibrary.app.viewmodel.CardWriteFlow;
import com.smartlibrary.app.viewmodel.PhotoReadFlow;
import com.smartlibrary.app.viewmodel.PhotoWriteFlow;
import com.smartlibrary.app.viewmodel.ProfileWriteFlow;
import com.smartlibrary.app.viewmodel.UnblockFlow;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okhttp3.mockwebserver.SocketPolicy;
import okio.Buffer;
import okio.ByteString;

/**
 * M3 FINAL — Mock HTTP test (MockWebServer; KHÔNG phải Backend thật/JCIDE): {@link CardSessionLifecycle} + các flow M3
 * trên {@code RemoteCardSessionRepository}/{@code RemoteCardDataRepository} thật. Endpoint theo Master Spec §5.3; JSON
 * phản hồi là DTO ĐỀ XUẤT (Backend chưa công bố REST_API_CONTRACT_M3.md). PUK/PIN là giá trị giả lập.
 */
public class CardDataMockHttpTest {
    private static final String ADMIN_AUTH = CredentialStore.basic("demo-admin", "pw");
    private static final String READER = "JAVACOS Virtual Contact Reader 0";
    private static final String SID = "7c2e3d4f-5a6b-4c7d-8e9f-0a1b2c3d4e5f";
    private static final String UID = "0A0B0C0D0E0F1011";

    private static String status(String state, int pin, int puk) {
        return "{\"cardUid\":\"" + UID + "\",\"appletState\":\"" + state + "\",\"pinTriesLeft\":" + pin
                + ",\"pukTriesLeft\":" + puk + ",\"readAt\":\"2026-12-04T09:00:00Z\",\"cardId\":2,\"studentId\":6}";
    }

    private static String open201(String st) {
        return "{\"data\":{\"sessionId\":\"" + SID + "\",\"readerName\":\"" + READER
                + "\",\"connectionStatus\":\"CONNECTED\",\"idleExpiresAt\":\"2026-12-04T09:02:00Z\",\"status\":" + st + "}}";
    }

    private MockWebServer server;
    private final LinkedBlockingQueue<Runnable> main = new LinkedBlockingQueue<>();
    private CardSessionLifecycle life;
    private RemoteCardDataRepository remote;
    private CardDataRepository data;

    private <T> RepoCallback<T> onMain(RepoCallback<T> cb) { return r -> main.add(() -> cb.onResult(r)); }

    @Before
    public void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        CredentialStore store = new CredentialStore();
        store.set(ADMIN_AUTH);
        ApiService api = ApiClient.create(server.url("/").toString(), store);
        RemoteCalls calls = new RemoteCalls(null);
        RemoteCardSessionRepository sessions = new RemoteCardSessionRepository(api, calls, store);
        remote = new RemoteCardDataRepository(api, calls);
        life = new CardSessionLifecycle(new CardSessionRepository() {
            @Override public void readers(RepoCallback<List<VirtualReader>> cb) { sessions.readers(onMain(cb)); }

            @Override public void open(String r, RepoCallback<CardSession> cb) { sessions.open(r, onMain(cb)); }

            @Override public void status(String s, RepoCallback<ChipStatus> cb) { sessions.status(s, onMain(cb)); }

            @Override public void close(String s, RepoCallback<Void> cb) { sessions.close(s, onMain(cb)); }
        });
        data = new CardDataRepository() {
            @Override public void unblock(String s, char[] k, char[] p, RepoCallback<CardWriteResult> cb) { remote.unblock(s, k, p, onMain(cb)); }

            @Override public void updateProfile(String s, String n, String d, String c, RepoCallback<CardWriteResult> cb) {
                remote.updateProfile(s, n, d, c, onMain(cb));
            }

            @Override public void writePhoto(String s, byte[] j, RepoCallback<CardWriteResult> cb) { remote.writePhoto(s, j, onMain(cb)); }

            @Override public void readPhoto(String s, RepoCallback<byte[]> cb) { remote.readPhoto(s, onMain(cb)); }
        };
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

    private static String line(RecordedRequest r) { return r.getMethod() + " " + r.getPath(); }

    private void insert(String st) throws Exception {
        server.enqueue(json(201, open201(st)));
        assertTrue(life.open(READER));
        pump();
        assertEquals("POST /api/v1/card-sessions", line(take()));
    }

    private static <F extends CardWriteFlow> F listen(F f, CardSessionLifecycle life) {
        f.setListener(new CardWriteFlow.Listener() {
            @Override public void onChanged() {}

            @Override public void onSessionInvalid(Result<?> r) { life.abandon(r); }
        });
        return f;
    }

    static byte[] jpeg(int n) {
        byte[] b = new byte[n];
        for (int i = 0; i < n; i++) b[i] = (byte) (i * 7);
        b[0] = (byte) 0xFF; b[1] = (byte) 0xD8; b[2] = (byte) 0xFF; b[n - 2] = (byte) 0xFF; b[n - 1] = (byte) 0xD9;
        return b;
    }

    // ---------- UNBLOCK ----------

    @Test
    public void unblock_statusCheckThenOnePost_exactBody_basicAuth() throws Exception {
        insert(status("PIN_BLOCKED", 0, 5));
        UnblockFlow f = listen(new UnblockFlow(life, data), life);
        server.enqueue(json(200, "{\"data\":" + status("PIN_BLOCKED", 0, 5) + "}"));
        server.enqueue(json(200, "{\"data\":{\"unblocked\":true,\"operationId\":41,\"cardUid\":\"" + UID + "\",\"cardId\":2,"
                + "\"appletState\":\"ACTIVE\",\"pinTriesLeft\":3,\"pukTriesLeft\":5,\"pinVerified\":false,"
                + "\"unblockedAt\":\"2026-12-05T02:00:00Z\"}}"));
        assertTrue(f.submit("24681357".toCharArray(), "9753".toCharArray(), "9753".toCharArray()));
        pump();
        assertEquals(CardWriteFlow.State.SUCCEEDED, f.state());
        assertEquals(3, f.result().pinTriesLeft);
        assertEquals(5, f.result().pukTriesLeft);
        assertFalse(f.result().pinVerified);
        assertEquals(Long.valueOf(41), f.result().operationId);
        assertEquals("GET /api/v1/card-sessions/" + SID + "/status", line(take()));
        RecordedRequest post = take();
        assertEquals("POST /api/v1/card-sessions/" + SID + "/unblock", line(post));
        assertEquals(ADMIN_AUTH, post.getHeader("Authorization"));
        assertEquals("{\"puk\":\"24681357\",\"newPin\":\"9753\"}", post.getBody().readUtf8());
        assertEquals(3, server.getRequestCount());
    }

    @Test
    public void unblock_wrongPuk422_pukTriesFromDetails_noRetry() throws Exception {
        insert(status("ACTIVE", 3, 5));
        UnblockFlow f = listen(new UnblockFlow(life, data), life);
        server.enqueue(json(200, "{\"data\":" + status("ACTIVE", 3, 5) + "}"));
        server.enqueue(json(422, "{\"error\":{\"code\":\"CARD_PUK_INCORRECT\",\"message\":\"PUK incorrect\",\"requestId\":\"r1\","
                + "\"details\":{\"pukTriesLeft\":4}}}"));
        f.submit("24681357".toCharArray(), "9753".toCharArray(), "9753".toCharArray());
        pump();
        assertEquals(CardWriteFlow.State.WRONG_SECRET, f.state());
        assertEquals(4, f.pukTriesLeft());
        assertFalse(f.message().contains("24681357"));
        assertEquals(3, server.getRequestCount());
    }

    @Test
    public void unblock_connectionDropAfterPost_notRetriedByOkHttp() throws Exception {
        insert(status("ACTIVE", 3, 5));
        UnblockFlow f = listen(new UnblockFlow(life, data), life);
        server.enqueue(json(200, "{\"data\":" + status("ACTIVE", 3, 5) + "}"));
        server.enqueue(json(200, "{\"data\":{}}").setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST));
        server.enqueue(json(200, "{\"data\":{}}"));
        f.submit("24681357".toCharArray(), "9753".toCharArray(), "9753".toCharArray());
        pump();
        assertEquals(CardWriteFlow.State.UNKNOWN, f.state());
        assertEquals(3, server.getRequestCount()); // đúng 1 POST unblock
    }

    // ---------- SET_INFO ----------

    @Test
    public void profile_patchUtf8Body_thenSucceeded() throws Exception {
        insert(status("ACTIVE", 3, 5));
        ProfileWriteFlow f = listen(new ProfileWriteFlow(life, data, sid -> true, null), life);
        server.enqueue(json(200, "{\"data\":" + status("ACTIVE", 3, 5) + "}"));
        server.enqueue(json(200, "{\"data\":{\"updated\":true,\"operationId\":42,\"cardId\":2,\"verified\":true,\"mysqlSynced\":true,"
                + "\"profile\":{\"cardUid\":\"" + UID + "\",\"studentCode\":\"M2DEMO02\",\"fullName\":\"Trần Thị B\","
                + "\"birthDate\":\"2003-01-02\",\"classDepartment\":\"KHMT\",\"expiryDate\":\"2030-12-04\","
                + "\"source\":\"CHIP\",\"readAt\":\"2026-12-05T02:00:00Z\"}}}"));
        assertTrue(f.submit("Trần Thị B", "2003-01-02", "KHMT"));
        pump();
        assertEquals(CardWriteFlow.State.SUCCEEDED, f.state());
        assertNotNull(f.result().profile);
        assertEquals("Trần Thị B", f.result().profile.fullName);
        assertEquals("2003-01-02", f.result().profile.birthDate);
        assertEquals("M2DEMO02", f.result().profile.studentCode);
        assertEquals(UID, f.result().cardUid);
        assertEquals(Boolean.TRUE, f.result().verified);
        assertEquals(Boolean.TRUE, f.result().mysqlSynced);
        take();
        RecordedRequest patch = take();
        assertEquals("PATCH /api/v1/card-sessions/" + SID + "/profile", line(patch));
        assertTrue(patch.getHeader("Content-Type").startsWith("application/json"));
        assertEquals("{\"fullName\":\"Trần Thị B\",\"dateOfBirth\":\"2003-01-02\",\"classDepartment\":\"KHMT\"}", patch.getBody().readUtf8());
    }

    @Test
    public void profile_notEncodable422_fieldErrors() throws Exception {
        insert(status("ACTIVE", 3, 5));
        ProfileWriteFlow f = listen(new ProfileWriteFlow(life, data, sid -> true, null), life);
        server.enqueue(json(200, "{\"data\":" + status("ACTIVE", 3, 5) + "}"));
        server.enqueue(json(422, "{\"error\":{\"code\":\"CARD_PROFILE_NOT_ENCODABLE\",\"message\":\"too long\",\"requestId\":\"r\","
                + "\"fieldErrors\":[{\"field\":\"fullName\",\"message\":\"exceeds 48 bytes\"}]}}"));
        f.submit("Tran B", "2004-05-06", "CNTT");
        pump();
        assertEquals(CardWriteFlow.State.REJECTED, f.state());
        assertNotNull(f.fieldErrors().get("fullName"));
    }

    @Test
    public void profile_unknown502_sessionDeleted_noSecondPatch() throws Exception {
        insert(status("ACTIVE", 3, 5));
        ProfileWriteFlow f = listen(new ProfileWriteFlow(life, data, sid -> true, null), life);
        server.enqueue(json(200, "{\"data\":" + status("ACTIVE", 3, 5) + "}"));
        server.enqueue(json(502, error("CARD_PROFILE_UPDATE_UNKNOWN", "unknown")));
        server.enqueue(json(404, error("CARD_SESSION_NOT_FOUND", "gone")));
        f.submit("Tran B", "2004-05-06", "CNTT");
        pump();
        assertEquals(CardWriteFlow.State.UNKNOWN, f.state());
        take();
        take();
        assertEquals("DELETE /api/v1/card-sessions/" + SID, line(take()));
        assertEquals(4, server.getRequestCount());
    }

    // ---------- SET_PHOTO / GET_PHOTO ----------

    @Test
    public void photo_put3072RawJpeg_thenReadBackMatches() throws Exception {
        insert(status("ACTIVE", 3, 5));
        PhotoWriteFlow w = listen(new PhotoWriteFlow(life, data, sid -> true), life);
        byte[] j = jpeg(3072);
        server.enqueue(json(200, "{\"data\":" + status("ACTIVE", 3, 5) + "}"));
        server.enqueue(json(200, "{\"data\":{\"stored\":true,\"operationId\":43,\"cardUid\":\"" + UID + "\",\"cardId\":2,"
                + "\"sizeBytes\":3072,\"blocks\":13,\"sha256\":\"" + ByteString.of(j).sha256().hex() + "\",\"verified\":true,"
                + "\"storedAt\":\"2026-12-05T02:00:00Z\"}}"));
        assertTrue(w.submit(j));
        pump();
        assertEquals(CardWriteFlow.State.SUCCEEDED, w.state());
        assertEquals(3072, w.result().photoBytes);
        take();
        RecordedRequest put = take();
        assertEquals("PUT /api/v1/card-sessions/" + SID + "/photo", line(put));
        assertEquals("image/jpeg", put.getHeader("Content-Type"));
        assertArrayEquals(j, put.getBody().readByteArray());

        PhotoReadFlow r = new PhotoReadFlow(life, data, sid -> true);
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "image/jpeg")
                .setHeader("X-Photo-Sha256", ByteString.of(j).sha256().hex()).setHeader("X-Photo-Source", "CHIP")
                .setBody(new Buffer().write(j)));
        assertTrue(r.read());
        pump();
        RecordedRequest get = take();
        assertEquals("GET /api/v1/card-sessions/" + SID + "/photo", line(get));
        assertEquals("image/jpeg, application/json", get.getHeader("Accept"));
        assertEquals(PhotoReadFlow.State.LOADED, r.state());
        assertTrue(r.matches(w.written()));
    }

    @Test
    public void photoRead_jsonBase64_accepted_corrupt_rejected_404_empty() throws Exception {
        byte[] j = jpeg(300);
        AtomicReference<Result<byte[]>> out = new AtomicReference<>();
        server.enqueue(json(200, "{\"data\":{\"imageBase64\":\"" + ByteString.of(j).base64() + "\",\"photoBytes\":300}}"));
        remote.readPhoto(SID, out::set);
        waitFor(out);
        assertArrayEquals(j, out.get().data);

        out.set(null);
        byte[] broken = Arrays.copyOf(j, 200); // thiếu EOI → ảnh cụt
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "image/jpeg").setBody(new Buffer().write(broken)));
        remote.readPhoto(SID, out::set);
        waitFor(out);
        assertEquals(Result.BAD_RESPONSE, out.get().code);
        assertNull(out.get().data);

        out.set(null);
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "image/jpeg").setBody(new Buffer().write(jpeg(3073))));
        remote.readPhoto(SID, out::set);
        waitFor(out);
        assertEquals(Result.BAD_RESPONSE, out.get().code);

        out.set(null);
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "image/jpeg")
                .setHeader("X-Photo-Sha256", "00" + ByteString.of(j).sha256().hex().substring(2)).setBody(new Buffer().write(j)));
        remote.readPhoto(SID, out::set);
        waitFor(out);
        assertEquals(Result.BAD_RESPONSE, out.get().code); // SHA-256 không khớp → không hiển thị

        out.set(null);
        server.enqueue(json(404, error("CARD_PHOTO_NOT_FOUND", "no photo")));
        remote.readPhoto(SID, out::set);
        waitFor(out);
        assertEquals("CARD_PHOTO_NOT_FOUND", out.get().code);
    }

    @Test
    public void photo_connectionDropAfterPut_singleRequest_unknown() throws Exception {
        insert(status("ACTIVE", 3, 5));
        PhotoWriteFlow w = listen(new PhotoWriteFlow(life, data, sid -> true), life);
        server.enqueue(json(200, "{\"data\":" + status("ACTIVE", 3, 5) + "}"));
        server.enqueue(json(200, "{\"data\":{}}").setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST));
        server.enqueue(json(200, "{\"data\":{}}"));
        w.submit(jpeg(1000));
        pump();
        assertEquals(CardWriteFlow.State.UNKNOWN, w.state());
        assertEquals(3, server.getRequestCount());
    }

    @Test
    public void photo_tooLargeNeverLeavesDevice() throws Exception {
        AtomicReference<Result<CardWriteResult>> out = new AtomicReference<>();
        remote.writePhoto(SID, jpeg(3073), out::set);
        assertEquals(Result.INVALID, out.get().code);
        assertEquals(0, server.getRequestCount());
    }

    private static <T> void waitFor(AtomicReference<T> ref) throws InterruptedException {
        for (int i = 0; i < 100 && ref.get() == null; i++) Thread.sleep(50);
        assertNotNull(ref.get());
    }

    @Test
    public void contractErrors_415_406_writeUnknownWithDetails() throws Exception {
        insert(status("ACTIVE", 3, 5));
        PhotoWriteFlow w = listen(new PhotoWriteFlow(life, data, sid -> true), life);
        server.enqueue(json(200, "{\"data\":" + status("ACTIVE", 3, 5) + "}"));
        server.enqueue(json(502, "{\"error\":{\"code\":\"CARD_WRITE_UNKNOWN\",\"message\":\"unknown\",\"requestId\":\"r\","
                + "\"details\":{\"operation\":\"SET_PHOTO\",\"outcome\":\"UNKNOWN\",\"operationId\":44,"
                + "\"blocksAcknowledged\":5,\"totalBlocks\":13}}}"));
        server.enqueue(json(404, error("CARD_SESSION_NOT_FOUND", "gone")));
        w.submit(jpeg(3000));
        pump();
        assertEquals(CardWriteFlow.State.UNKNOWN, w.state());
        assertTrue(w.message().contains("không nhận được phản hồi"));
        take(); take();
        assertEquals("DELETE /api/v1/card-sessions/" + SID, line(take()));
        assertEquals(4, server.getRequestCount());

        AtomicReference<Result<CardWriteResult>> out = new AtomicReference<>();
        server.enqueue(json(415, error("UNSUPPORTED_MEDIA_TYPE", "x")));
        remote.writePhoto(SID, jpeg(100), out::set);
        waitFor(out);
        assertEquals("UNSUPPORTED_MEDIA_TYPE", out.get().code);
        assertEquals(415, out.get().httpStatus);
        AtomicReference<Result<byte[]>> out2 = new AtomicReference<>();
        server.enqueue(json(406, error("NOT_ACCEPTABLE", "x")));
        remote.readPhoto(SID, out2::set);
        waitFor(out2);
        assertEquals("NOT_ACCEPTABLE", out2.get().code);
    }

    @Test
    public void unblock_destroyedOnLastWrongPuk_cardInvalid() throws Exception {
        insert(status("PIN_BLOCKED", 0, 1));
        UnblockFlow f = listen(new UnblockFlow(life, data), life);
        server.enqueue(json(200, "{\"data\":" + status("PIN_BLOCKED", 0, 1) + "}"));
        server.enqueue(json(409, "{\"error\":{\"code\":\"CARD_DESTROYED\",\"message\":\"destroyed\",\"requestId\":\"r\","
                + "\"details\":{\"pukTriesLeft\":0}}}"));
        f.submit("24681357".toCharArray(), "9753".toCharArray(), "9753".toCharArray());
        pump();
        assertEquals(CardWriteFlow.State.CARD_INVALID, f.state());
        assertFalse(f.canSubmit());
        assertEquals(3, server.getRequestCount());
    }

    /** Remote mode: M3 luôn là REST thật, không phải MockCardRepository. */
    @Test
    public void remoteMode_usesRealRestRepository_notMock() {
        assertTrue(RepositoryProvider.cardUnblock() instanceof RemoteCardDataRepository);
        assertTrue(RepositoryProvider.cardProfileWrite() instanceof RemoteCardDataRepository);
        assertTrue(RepositoryProvider.cardPhoto() instanceof RemoteCardDataRepository);
    }
}
