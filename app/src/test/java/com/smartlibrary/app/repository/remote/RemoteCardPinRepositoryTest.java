package com.smartlibrary.app.repository.remote;

import static com.smartlibrary.app.repository.remote.BackendJson.error;
import static com.smartlibrary.app.repository.remote.BackendJson.json;
import static com.smartlibrary.app.repository.remote.BackendJson.unauthorized;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.smartlibrary.app.model.PinVerification;
import com.smartlibrary.app.model.ProtectedProfile;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.network.ApiClient;
import com.smartlibrary.app.network.CredentialStore;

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
 * Mock HTTP test (MockWebServer) cho VERIFY_PIN / GET_INFO — JSON theo REST_API_CONTRACT_M2_DRAFT §0, §3, §4
 * và source Backend 9c5f591 ({@code VerifyPinResponse}, {@code CardProfileResponse}, {@code ApiError.details},
 * {@code ErrorCode}). KHÔNG phải kiểm thử với Backend thật / JCIDE.
 */
public class RemoteCardPinRepositoryTest {
    private static final String ADMIN_AUTH = CredentialStore.basic("demo-admin", "pw");
    private static final String SID = "5b9acce8-4fe7-4f34-b45a-141605d6404e";
    static final String VERIFY_200 = "{\"data\":{\"verified\":true,\"cardUid\":\"F102030405060708\",\"appletState\":\"ACTIVE\","
            + "\"pinTriesLeft\":3,\"verifiedAt\":\"2026-12-03T10:20:01.120Z\"}}";
    static final String PROFILE_200 = "{\"data\":{\"cardUid\":\"F102030405060708\",\"studentCode\":\"PCSC-TEST-01\","
            + "\"fullName\":\"Sinh viên thử\",\"birthDate\":null,\"classDepartment\":\"PCSC QA\",\"expiryDate\":\"2030-12-31\","
            + "\"source\":\"CHIP\",\"readAt\":\"2026-12-03T10:20:40.513Z\"}}";

    private MockWebServer server;
    private RemoteCardPinRepository repo;
    private final AtomicInteger sessionRejected = new AtomicInteger();

    /** Lỗi có {@code details} như {@code ApiError} (JsonInclude NON_EMPTY: bỏ fieldErrors/details khi rỗng). */
    static String errorWithDetails(String code, String message, String detailsJson) {
        return "{\"error\":{\"code\":\"" + code + "\",\"message\":\"" + message
                + "\",\"requestId\":\"105c2bb1-d051-43c8-b319-c7cfb8a1973e\",\"details\":" + detailsJson + "}}";
    }

    @Before
    public void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        CredentialStore store = new CredentialStore();
        store.set(ADMIN_AUTH);
        repo = new RemoteCardPinRepository(ApiClient.create(server.url("/").toString(), store),
                new RemoteCalls(sessionRejected::incrementAndGet));
    }

    @After
    public void tearDown() throws IOException { server.shutdown(); }

    private RecordedRequest taken() throws InterruptedException {
        RecordedRequest r = server.takeRequest(5, TimeUnit.SECONDS);
        if (r == null) throw new AssertionError("Không có request");
        return r;
    }

    private Result<PinVerification> verify(String pin) throws InterruptedException {
        Await<PinVerification> a = new Await<>();
        repo.verifyPin(SID, pin.toCharArray(), a);
        return a.get();
    }

    private Result<ProtectedProfile> profile() throws InterruptedException {
        Await<ProtectedProfile> a = new Await<>();
        repo.profile(SID, a);
        return a.get();
    }

    // ---------- VERIFY_PIN ----------

    @Test
    public void verify_200_parses_andSendsPinAsJsonString_withBasicAuth() throws Exception {
        server.enqueue(json(200, VERIFY_200));
        Result<PinVerification> r = verify("1234");
        assertTrue(r.isOk());
        assertEquals("F102030405060708", r.data.cardUid);
        assertEquals("ACTIVE", r.data.appletState);
        assertEquals(3, r.data.pinTriesLeft);
        assertEquals("2026-12-03T10:20:01.120Z", r.data.verifiedAt);
        RecordedRequest req = taken();
        assertEquals("POST", req.getMethod());
        assertEquals("/api/v1/card-sessions/" + SID + "/verify-pin", req.getPath());
        assertEquals(ADMIN_AUTH, req.getHeader("Authorization"));
        assertTrue(req.getHeader("Content-Type").startsWith("application/json"));
        assertEquals("{\"pin\":\"1234\"}", req.getBody().readUtf8()); // Backend VerifyPinRequest(char[] pin) đọc chuỗi
    }

    @Test
    public void verify_callerPinArrayIsWiped() throws Exception {
        server.enqueue(json(200, VERIFY_200));
        char[] pin = "123456".toCharArray();
        Await<PinVerification> a = new Await<>();
        repo.verifyPin(SID, pin, a);
        for (char c : pin) assertEquals('\0', c);
        assertTrue(a.get().isOk());
        assertEquals("{\"pin\":\"123456\"}", taken().getBody().readUtf8());
    }

    @Test
    public void verify_422_incorrect_readsDetailsPinTriesLeft() throws Exception {
        server.enqueue(json(422, errorWithDetails("CARD_PIN_INCORRECT", "Incorrect PIN", "{\"pinTriesLeft\":2}")));
        Result<PinVerification> r = verify("1111");
        assertEquals("CARD_PIN_INCORRECT", r.code);
        assertEquals(422, r.httpStatus);
        assertEquals(2, r.triesLeft);
        assertEquals(2.0, ((Number) r.details.get("pinTriesLeft")).doubleValue(), 0);
        assertEquals("PIN không đúng.", r.message);
        assertEquals(0, sessionRejected.get()); // lỗi PIN không phải lỗi HTTP Basic
        assertEquals(1, server.getRequestCount());
    }

    @Test
    public void verify_422_lastTry_zeroLeft() throws Exception {
        server.enqueue(json(422, errorWithDetails("CARD_PIN_INCORRECT", "Incorrect PIN", "{\"pinTriesLeft\":0}")));
        assertEquals(0, verify("1111").triesLeft);
    }

    @Test
    public void verify_409_blocked_zeroTries() throws Exception {
        server.enqueue(json(409, errorWithDetails("CARD_PIN_BLOCKED",
                "The card PIN is blocked; it must be unblocked with the PUK", "{\"pinTriesLeft\":0}")));
        Result<PinVerification> r = verify("1234");
        assertEquals("CARD_PIN_BLOCKED", r.code);
        assertEquals(409, r.httpStatus);
        assertEquals(0, r.triesLeft);
    }

    @Test
    public void verify_409_notIssued_and_destroyed_noDetails() throws Exception {
        server.enqueue(json(409, error("CARD_NOT_ISSUED", "The card has not been issued")));
        server.enqueue(json(409, error("CARD_DESTROYED", "The card is destroyed (PUK tries exhausted)")));
        Result<PinVerification> a = verify("1234");
        assertEquals("CARD_NOT_ISSUED", a.code);
        assertEquals(-1, a.triesLeft);
        assertTrue(a.details.isEmpty());
        assertEquals("CARD_DESTROYED", verify("1234").code);
    }

    @Test
    public void verify_404_sessionNotFound_and_409_mismatch() throws Exception {
        server.enqueue(json(404, error("CARD_SESSION_NOT_FOUND", "Card session not found or expired")));
        server.enqueue(json(409, error("CARD_MISMATCH", "The card in the reader changed; open a new session")));
        Result<PinVerification> a = verify("1234");
        assertEquals("CARD_SESSION_NOT_FOUND", a.code);
        assertEquals(404, a.httpStatus);
        assertEquals("CARD_MISMATCH", verify("1234").code);
        assertEquals(0, sessionRejected.get());
    }

    @Test
    public void verify_400_validation_fieldError_noPinEcho() throws Exception {
        server.enqueue(json(400, "{\"error\":{\"code\":\"VALIDATION_FAILED\",\"message\":\"Request validation failed\","
                + "\"requestId\":\"r\",\"fieldErrors\":[{\"field\":\"pin\",\"message\":\"must be 4-6 digits\"}]}}"));
        Result<PinVerification> r = verify("1234");
        assertEquals("VALIDATION_FAILED", r.code);
        assertTrue(r.fieldErrors.containsKey("pin"));
        assertFalse(r.message.contains("1234"));
    }

    @Test
    public void verify_403_student_isNotLoginExpiry() throws Exception {
        server.enqueue(json(403, error("ACCESS_DENIED", "You do not have permission to access this resource")));
        Result<PinVerification> r = verify("1234");
        assertEquals("ACCESS_DENIED", r.code);
        assertEquals(403, r.httpStatus);
        assertEquals(0, sessionRejected.get());
    }

    @Test
    public void verify_401_expiresLogin() throws Exception {
        server.enqueue(unauthorized("AUTHENTICATION_REQUIRED", "Authentication is required"));
        assertEquals(401, verify("1234").httpStatus);
        assertEquals(1, sessionRejected.get());
    }

    @Test
    public void verify_502_transport() throws Exception {
        server.enqueue(json(502, error("CARD_COMMUNICATION_FAILED", "Communication with the card failed")));
        Result<PinVerification> r = verify("1234");
        assertEquals("CARD_COMMUNICATION_FAILED", r.code);
        assertEquals(502, r.httpStatus);
    }

    @Test
    public void verify_nonDigitPin_rejectedLocally_noRequest() throws Exception {
        Result<PinVerification> r = verify("12a4");
        assertEquals(Result.INVALID, r.code);
        assertEquals(0, server.getRequestCount());
    }

    @Test
    public void verify_verifiedFalse_isBadResponse() throws Exception {
        server.enqueue(json(200, "{\"data\":{\"verified\":false,\"cardUid\":\"F1\",\"appletState\":\"ACTIVE\",\"pinTriesLeft\":3}}"));
        assertEquals(Result.BAD_RESPONSE, verify("1234").code);
    }

    @Test
    public void verify_connectionDroppedAfterRequest_isNetwork_sentOnlyOnce() throws Exception {
        server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST));
        server.enqueue(json(200, VERIFY_200)); // nếu OkHttp gửi lại ngầm, request thứ 2 sẽ nhận 200
        Result<PinVerification> r = verify("1234");
        assertEquals(Result.NETWORK, r.code);
        assertEquals(1, server.getRequestCount());
    }

    // ---------- GET_INFO ----------

    @Test
    public void profile_200_birthDateNull() throws Exception {
        server.enqueue(json(200, PROFILE_200));
        Result<ProtectedProfile> r = profile();
        assertTrue(r.isOk());
        ProtectedProfile p = r.data;
        assertEquals("F102030405060708", p.cardUid);
        assertEquals("PCSC-TEST-01", p.studentCode);
        assertEquals("Sinh viên thử", p.fullName);
        assertNull(p.birthDate);
        assertEquals("PCSC QA", p.classDepartment);
        assertEquals("2030-12-31", p.expiryDate);
        assertEquals("2026-12-03T10:20:40.513Z", p.readAt);
        assertFalse(p.toString().contains("PCSC-TEST-01"));
        RecordedRequest req = taken();
        assertEquals("GET", req.getMethod());
        assertEquals("/api/v1/card-sessions/" + SID + "/profile", req.getPath());
        assertEquals(ADMIN_AUTH, req.getHeader("Authorization"));
    }

    @Test
    public void profile_409_pinNotVerified() throws Exception {
        server.enqueue(json(409, error("CARD_PIN_NOT_VERIFIED", "Verify the card PIN in this card session first")));
        Result<ProtectedProfile> r = profile();
        assertEquals("CARD_PIN_NOT_VERIFIED", r.code);
        assertEquals(409, r.httpStatus);
        assertNull(r.data);
    }

    @Test
    public void profile_502_responseInvalid_and_404_session() throws Exception {
        server.enqueue(json(502, error("CARD_RESPONSE_INVALID", "Card returned an invalid response")));
        server.enqueue(json(404, error("CARD_SESSION_NOT_FOUND", "Card session not found or expired")));
        assertEquals("CARD_RESPONSE_INVALID", profile().code);
        assertEquals("CARD_SESSION_NOT_FOUND", profile().code);
    }

    @Test
    public void profile_403_student() throws Exception {
        server.enqueue(json(403, error("ACCESS_DENIED", "You do not have permission to access this resource")));
        assertEquals(403, profile().httpStatus);
        assertEquals(0, sessionRejected.get());
    }

    @Test
    public void profile_missingRequiredField_isBadResponse() throws Exception {
        server.enqueue(json(200, "{\"data\":{\"cardUid\":\"F1\",\"studentCode\":null,\"fullName\":\"X\"}}"));
        assertEquals(Result.BAD_RESPONSE, profile().code);
    }

    @Test
    public void intDetail_handlesMissingAndWrongTypes() {
        assertEquals(-1, RemoteCalls.intDetail(null, "pinTriesLeft"));
        assertEquals(-1, RemoteCalls.intDetail(java.util.Collections.singletonMap("pinTriesLeft", "2"), "pinTriesLeft"));
        assertEquals(2, RemoteCalls.intDetail(java.util.Collections.singletonMap("pinTriesLeft", 2.0), "pinTriesLeft"));
    }
}
