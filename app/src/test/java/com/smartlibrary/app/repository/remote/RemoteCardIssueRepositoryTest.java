package com.smartlibrary.app.repository.remote;

import static com.smartlibrary.app.repository.remote.BackendJson.error;
import static com.smartlibrary.app.repository.remote.BackendJson.json;
import static com.smartlibrary.app.repository.remote.BackendJson.unauthorized;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.smartlibrary.app.model.IssuedCard;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.network.ApiClient;
import com.smartlibrary.app.network.CredentialStore;
import com.smartlibrary.app.network.dto.IssueBody;
import com.smartlibrary.app.repository.CardIssueRepository;
import com.smartlibrary.app.viewmodel.IssueFlow;
import com.smartlibrary.app.viewmodel.IssueFlowTestAccess;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okhttp3.mockwebserver.SocketPolicy;

/**
 * Mock HTTP test (MockWebServer) cho {@code POST /cards/issue} và reconcile — JSON theo REST_API_CONTRACT_M2_APPROVED
 * §0, §1, §2 (M2 v1.0, Backend 6ca55a2: {@code IssueCardRequest}, {@code IssueCardResponse}, {@code ReconcileIssueRequest},
 * {@code ErrorCode}). KHÔNG phải kiểm thử với Backend thật / JCIDE; không có ISSUE_CARD thật.
 */
public class RemoteCardIssueRepositoryTest {
    private static final String ADMIN_AUTH = CredentialStore.basic("demo-admin", "pw");
    private static final String KEY = "4f0e5a52-7d1c-4a8e-9a43-0c3f1f5c2b77";
    private static final String SID = "34a17562-ce9f-4c8a-8140-7785a9de0614";
    private static final String PIN = "908172";
    private static final String PUK = "56473829";
    static final String ISSUE_201 = "{\"data\":{\"operationId\":122,\"operationStatus\":\"SUCCEEDED\",\"cardId\":229,"
            + "\"cardUid\":\"A1B2C3D4E5F60718\",\"studentId\":14,\"issuanceStatus\":\"ISSUED\",\"managementStatus\":\"ACTIVE\","
            + "\"expiresOn\":\"2030-12-31\",\"issuedAt\":\"2026-12-03T10:17:30.237Z\",\"replayed\":false,"
            + "\"chip\":{\"appletState\":\"ACTIVE\",\"pinTriesLeft\":3,\"pukTriesLeft\":5,\"readAt\":\"2026-12-03T10:17:30.237Z\"}}}";
    static final String ISSUE_REPLAY_200 = "{\"data\":{\"operationId\":122,\"operationStatus\":\"SUCCEEDED\",\"cardId\":229,"
            + "\"cardUid\":\"A1B2C3D4E5F60718\",\"studentId\":14,\"issuanceStatus\":\"ISSUED\",\"managementStatus\":\"ACTIVE\","
            + "\"expiresOn\":\"2030-12-31\",\"issuedAt\":\"2026-12-03T10:17:30.237Z\",\"replayed\":true,\"chip\":null}}";
    static final String RECONCILED_200 = "{\"data\":{\"operationId\":122,\"operationStatus\":\"RECONCILED\",\"cardId\":229,"
            + "\"cardUid\":\"A1B2C3D4E5F60718\",\"studentId\":14,\"issuanceStatus\":\"ISSUED\",\"managementStatus\":\"ACTIVE\","
            + "\"expiresOn\":\"2030-12-31\",\"issuedAt\":\"2026-12-03T10:40:02.100Z\",\"replayed\":true,"
            + "\"chip\":{\"appletState\":\"ACTIVE\",\"pinTriesLeft\":3,\"pukTriesLeft\":5,\"readAt\":\"2026-12-03T10:40:02.100Z\"}}}";

    private MockWebServer server;
    private RemoteCardIssueRepository repo;
    private final AtomicInteger sessionRejected = new AtomicInteger();

    static String err(String code, String message, String detailsJson) {
        return "{\"error\":{\"code\":\"" + code + "\",\"message\":\"" + message
                + "\",\"requestId\":\"105c2bb1-d051-43c8-b319-c7cfb8a1973e\",\"details\":" + detailsJson + "}}";
    }

    @Before
    public void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        CredentialStore store = new CredentialStore();
        store.set(ADMIN_AUTH);
        repo = new RemoteCardIssueRepository(ApiClient.create(server.url("/").toString(), store),
                new RemoteCalls(sessionRejected::incrementAndGet));
    }

    @After
    public void tearDown() throws IOException { server.shutdown(); }

    private RecordedRequest taken() throws InterruptedException {
        RecordedRequest r = server.takeRequest(5, TimeUnit.SECONDS);
        if (r == null) throw new AssertionError("Không có request");
        return r;
    }

    private Result<IssuedCard> issue() throws InterruptedException {
        Await<IssuedCard> a = new Await<>();
        repo.issue(KEY, SID, 14L, PIN.toCharArray(), PUK.toCharArray(), "2030-12-31", a);
        return a.get();
    }

    private Result<IssuedCard> reconcile() throws InterruptedException {
        Await<IssuedCard> a = new Await<>();
        repo.reconcile(122L, "db90c95e-f24a-4887-9bd6-61b32535ddbe", a);
        return a.get();
    }

    private static void assertNoSecrets(Result<?> r) {
        String all = r.message + r.fieldErrors + r.details + r;
        assertFalse(all.contains(PIN));
        assertFalse(all.contains(PUK));
    }

    // ---------- ISSUE ----------

    @Test
    public void issue201_requestMatchesApprovedContract_noCardId() throws Exception {
        server.enqueue(json(201, ISSUE_201).setHeader("Cache-Control", "no-store"));
        Result<IssuedCard> r = issue();
        assertTrue(r.isOk());
        IssuedCard c = r.data;
        assertEquals(122, c.operationId);
        assertEquals("SUCCEEDED", c.operationStatus);
        assertEquals(229, c.cardId);
        assertEquals("A1B2C3D4E5F60718", c.cardUid);
        assertEquals(14, c.studentId);
        assertEquals("ISSUED", c.issuanceStatus);
        assertEquals("ACTIVE", c.managementStatus);
        assertEquals("2030-12-31", c.expiresOn);
        assertFalse(c.replayed);
        assertNotNull(c.chip);
        assertEquals("ACTIVE", c.chip.appletState);
        assertEquals(5, c.chip.pukTriesLeft);

        RecordedRequest req = taken();
        assertEquals("POST", req.getMethod());
        assertEquals("/api/v1/cards/issue", req.getPath());
        assertEquals(ADMIN_AUTH, req.getHeader("Authorization"));
        assertTrue(req.getHeader("Content-Type").startsWith("application/json"));
        JsonObject body = JsonParser.parseString(req.getBody().readUtf8()).getAsJsonObject();
        assertEquals(6, body.size()); // đúng 6 trường §1.1; không cardUid/cardId/policy
        assertEquals(KEY, body.get("idempotencyKey").getAsString());
        assertEquals(SID, body.get("sessionId").getAsString());
        assertEquals(14, body.get("studentId").getAsLong());
        assertTrue(body.get("pin").isJsonPrimitive() && body.get("pin").getAsJsonPrimitive().isString());
        assertEquals(PIN, body.get("pin").getAsString());
        assertEquals(PUK, body.get("puk").getAsString());
        assertEquals("2030-12-31", body.get("expiresOn").getAsString());
        assertFalse(body.has("cardUid"));
        assertFalse(body.has("policy"));
    }

    @Test
    public void issue_callerArraysNotWiped_soSameBodyCanBeResent() throws Exception {
        server.enqueue(json(201, ISSUE_201));
        char[] pin = PIN.toCharArray();
        char[] puk = PUK.toCharArray();
        Await<IssuedCard> a = new Await<>();
        repo.issue(KEY, SID, 14L, pin, puk, "2030-12-31", a);
        a.get();
        assertEquals(PIN, new String(pin)); // IssueFlow giữ để retry; IssueFlow tự xoá khi có kết quả cuối
        assertEquals(PUK, new String(puk));
    }

    @Test
    public void issue200_replayed_chipNull() throws Exception {
        server.enqueue(json(200, ISSUE_REPLAY_200));
        Result<IssuedCard> r = issue();
        assertTrue(r.isOk());
        assertTrue(r.data.replayed);
        assertNull(r.data.chip);
    }

    @Test
    public void issueResponse_ignoresAnyPukLikeFields_modelHasNoPuk() throws Exception {
        // Nếu Backend (sai hợp đồng) trả thêm puk/pukDelivery/truncatedFields: bị bỏ qua, không đi vào model.
        server.enqueue(json(201, ISSUE_201.replace("\"replayed\":false",
                "\"replayed\":false,\"puk\":\"99999999\",\"pukDelivery\":\"ONCE\",\"truncatedFields\":[\"fullName\"]")));
        Result<IssuedCard> r = issue();
        assertTrue(r.isOk());
        for (java.lang.reflect.Field f : IssuedCard.class.getDeclaredFields()) {
            assertFalse(f.getName().toLowerCase().contains("puk"));
        }
    }

    @Test
    public void issue400_validation_fieldErrors_noEcho() throws Exception {
        server.enqueue(json(400, "{\"error\":{\"code\":\"VALIDATION_FAILED\",\"message\":\"Request validation failed\",\"requestId\":\"r\","
                + "\"fieldErrors\":[{\"field\":\"puk\",\"message\":\"must be 8-8 digits\"},{\"field\":\"expiresOn\","
                + "\"message\":\"must be after today (Asia/Ho_Chi_Minh) and at most 10 years ahead\"}]}}"));
        Result<IssuedCard> r = issue();
        assertEquals("VALIDATION_FAILED", r.code);
        assertEquals(400, r.httpStatus);
        assertTrue(r.fieldErrors.containsKey("puk"));
        assertTrue(r.fieldErrors.containsKey("expiresOn"));
        assertNoSecrets(r);
    }

    @Test
    public void issue422_profileNotEncodable_listsFields() throws Exception {
        server.enqueue(json(422, "{\"error\":{\"code\":\"CARD_PROFILE_NOT_ENCODABLE\",\"message\":\"Student data cannot be written to the card\","
                + "\"fieldErrors\":[{\"field\":\"fullName\",\"message\":\"must be at most 48 UTF-8 bytes (Unicode NFC), got 63\"},"
                + "{\"field\":\"classDepartment\",\"message\":\"must be at most 32 UTF-8 bytes (Unicode NFC), got 49\"},"
                + "{\"field\":\"dateOfBirth\",\"message\":\"is required\"}]}}"));
        Result<IssuedCard> r = issue();
        assertEquals("CARD_PROFILE_NOT_ENCODABLE", r.code);
        assertEquals(422, r.httpStatus);
        assertEquals(3, r.fieldErrors.size());
        assertTrue(r.fieldErrors.containsKey("dateOfBirth"));
    }

    @Test
    public void issue409_conflicts() throws Exception {
        server.enqueue(json(409, error("STUDENT_ALREADY_HAS_CARD", "Student already has a current card")));
        server.enqueue(json(409, error("CARD_NOT_BLANK", "The card is not blank")));
        server.enqueue(json(409, err("CARD_NOT_BLANK", "The card rejected ISSUE", "{\"operationId\":123,\"sw\":\"6985\"}")));
        server.enqueue(json(409, error("IDEMPOTENCY_KEY_REUSED", "Idempotency key already used")));
        server.enqueue(json(409, error("CARD_OPERATION_IN_PROGRESS", "In progress")));
        assertEquals("STUDENT_ALREADY_HAS_CARD", issue().code);
        Result<IssuedCard> plain = issue();
        assertEquals("CARD_NOT_BLANK", plain.code);
        assertTrue(plain.details.isEmpty());
        Result<IssuedCard> sw = issue();
        assertEquals("6985", RemoteCalls.stringDetail(sw.details, "sw"));
        assertEquals(123, RemoteCalls.longDetail(sw.details, "operationId"));
        assertEquals("IDEMPOTENCY_KEY_REUSED", issue().code);
        assertEquals("CARD_OPERATION_IN_PROGRESS", issue().code);
    }

    @Test
    public void issue502_rejected_and_notSent_carryOperationId() throws Exception {
        server.enqueue(json(502, err("CARD_COMMAND_REJECTED", "Card rejected the command", "{\"operationId\":124,\"sw\":\"6A80\"}")));
        server.enqueue(json(504, err("CARD_TIMEOUT", "Card timeout", "{\"operationId\":125}")));
        Result<IssuedCard> a = issue();
        assertEquals("CARD_COMMAND_REJECTED", a.code);
        assertEquals(124, RemoteCalls.longDetail(a.details, "operationId"));
        Result<IssuedCard> b = issue();
        assertEquals("CARD_TIMEOUT", b.code);
        assertEquals(504, b.httpStatus);
    }

    @Test
    public void issue502_unknown_operationIdAndCardId() throws Exception {
        server.enqueue(json(502, err("CARD_OPERATION_UNKNOWN", "The outcome of the card operation is unknown",
                "{\"operationId\":122,\"cardId\":229}")));
        Result<IssuedCard> r = issue();
        assertEquals("CARD_OPERATION_UNKNOWN", r.code);
        assertEquals(502, r.httpStatus);
        assertEquals(122, RemoteCalls.longDetail(r.details, "operationId"));
        assertEquals(229, RemoteCalls.longDetail(r.details, "cardId"));
        assertEquals(1, server.getRequestCount());
        assertNoSecrets(r);
    }

    @Test
    public void issue422_operationFailed_replay() throws Exception {
        server.enqueue(json(422, err("CARD_OPERATION_FAILED", "The card operation failed",
                "{\"operationId\":122,\"failureReason\":\"NOT_SENT: reader unavailable\"}")));
        Result<IssuedCard> r = issue();
        assertEquals("CARD_OPERATION_FAILED", r.code);
        assertEquals("NOT_SENT: reader unavailable", RemoteCalls.stringDetail(r.details, "failureReason"));
    }

    @Test
    public void issue403_and_401() throws Exception {
        server.enqueue(json(403, error("ACCESS_DENIED", "You do not have permission to access this resource")));
        server.enqueue(unauthorized("AUTHENTICATION_REQUIRED", "Authentication is required"));
        assertEquals(403, issue().httpStatus);
        assertEquals(0, sessionRejected.get());
        assertEquals(401, issue().httpStatus);
        assertEquals(1, sessionRejected.get());
    }

    @Test
    public void issue_connectionDropped_isNetwork_sentExactlyOnce() throws Exception {
        server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST));
        server.enqueue(json(201, ISSUE_201)); // nếu OkHttp gửi lại ngầm, request thứ 2 sẽ thành công
        Result<IssuedCard> r = issue();
        assertEquals(Result.NETWORK, r.code);
        assertEquals(1, server.getRequestCount());
    }

    @Test
    public void issue_invalidSecrets_rejectedLocally_noRequest() throws Exception {
        Await<IssuedCard> a = new Await<>();
        repo.issue(KEY, SID, 14L, "12a4".toCharArray(), PUK.toCharArray(), "2030-12-31", a);
        assertEquals(Result.INVALID, a.get().code);
        Await<IssuedCard> b = new Await<>();
        repo.issue(KEY, SID, 14L, PIN.toCharArray(), "1234567".toCharArray(), "2030-12-31", b);
        assertEquals(Result.INVALID, b.get().code);
        assertEquals(0, server.getRequestCount());
    }

    @Test
    public void issueBody_redacted_oneShot_wipeable() throws Exception {
        IssueBody body = new IssueBody(KEY, SID, 14L, PIN.toCharArray(), PUK.toCharArray(), "2030-12-31");
        assertFalse(body.toString().contains(PIN));
        assertFalse(body.toString().contains(PUK));
        assertTrue(body.isOneShot());
        body.wipe();
        okio.Buffer buf = new okio.Buffer();
        body.writeTo(buf);
        String after = buf.readUtf8();
        assertFalse(after.contains(PIN));
        assertFalse(after.contains(PUK));
    }

    // ---------- RECONCILE ----------

    @Test
    public void reconcile200_bodyOnlySessionId() throws Exception {
        server.enqueue(json(200, RECONCILED_200));
        Result<IssuedCard> r = reconcile();
        assertTrue(r.isOk());
        assertEquals("RECONCILED", r.data.operationStatus);
        assertTrue(r.data.isReconciled());
        RecordedRequest req = taken();
        assertEquals("POST", req.getMethod());
        assertEquals("/api/v1/cards/operations/122/reconcile", req.getPath());
        assertEquals(ADMIN_AUTH, req.getHeader("Authorization"));
        JsonObject body = JsonParser.parseString(req.getBody().readUtf8()).getAsJsonObject();
        assertEquals(1, body.size());
        assertEquals("db90c95e-f24a-4887-9bd6-61b32535ddbe", body.get("sessionId").getAsString());
        assertFalse(body.has("sameCardConfirmed"));
    }

    @Test
    public void reconcile409_mismatch_blank_and_otherCard() throws Exception {
        server.enqueue(json(409, err("CARD_MISMATCH",
                "The card is BLANK: it cannot be proven to be the card of this operation, which stays UNKNOWN",
                "{\"operationId\":122,\"observedState\":\"BLANK\"}")));
        server.enqueue(json(409, err("CARD_MISMATCH", "The card in the reader is not the card of this operation, which stays UNKNOWN",
                "{\"operationId\":122,\"observedState\":\"ACTIVE\"}")));
        Result<IssuedCard> a = reconcile();
        assertEquals("CARD_MISMATCH", a.code);
        assertEquals("BLANK", RemoteCalls.stringDetail(a.details, "observedState"));
        assertEquals("ACTIVE", RemoteCalls.stringDetail(reconcile().details, "observedState"));
    }

    @Test
    public void reconcile_otherErrors() throws Exception {
        server.enqueue(json(422, err("CARD_OPERATION_FAILED", "The card operation failed", "{\"operationId\":122}")));
        server.enqueue(json(404, error("CARD_OPERATION_NOT_FOUND", "Card operation not found")));
        server.enqueue(json(404, error("CARD_SESSION_NOT_FOUND", "Card session not found or expired")));
        server.enqueue(json(403, error("ACCESS_DENIED", "denied")));
        assertEquals("CARD_OPERATION_FAILED", reconcile().code);
        assertEquals("CARD_OPERATION_NOT_FOUND", reconcile().code);
        assertEquals("CARD_SESSION_NOT_FOUND", reconcile().code);
        assertEquals(403, reconcile().httpStatus);
    }

    // ---------- IssueFlow + HTTP thật của MockWebServer ----------

    @Test
    public void flow_networkThenManualRetry_sendsIdenticalBody_replay200() throws Exception {
        server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST));
        server.enqueue(json(200, ISSUE_REPLAY_200));
        IssueFlow f = IssueFlowTestAccess.readyFlow(14L);
        AtomicInteger changes = new AtomicInteger();
        java.util.concurrent.CountDownLatch first = new java.util.concurrent.CountDownLatch(1);
        f.setListener(x -> { changes.incrementAndGet(); if (x.state() == IssueFlow.State.RETRY_SAME) first.countDown(); });
        assertTrue(f.send(repo));
        assertTrue(first.await(10, TimeUnit.SECONDS));
        assertEquals(1, server.getRequestCount()); // không retry ngầm
        String body1 = taken().getBody().readUtf8();
        java.util.concurrent.CountDownLatch done = new java.util.concurrent.CountDownLatch(1);
        f.setListener(x -> { if (x.state() == IssueFlow.State.SUCCEEDED) done.countDown(); });
        assertTrue(f.send(repo));
        assertTrue(done.await(10, TimeUnit.SECONDS));
        String body2 = taken().getBody().readUtf8();
        assertEquals(body1, body2);
        assertTrue(f.issued().replayed);
        assertFalse(f.hasSecrets());
    }

    @Test
    public void repositoryInterface_isImplemented() {
        CardIssueRepository r = repo;
        assertNotNull(r);
    }
}
