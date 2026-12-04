package com.smartlibrary.app.repository.remote;

import static com.smartlibrary.app.repository.remote.BackendJson.json;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.StudentAccount;
import com.smartlibrary.app.network.ApiClient;
import com.smartlibrary.app.network.ApiService;
import com.smartlibrary.app.network.CredentialStore;
import com.smartlibrary.app.viewmodel.StudentAccountFlow;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okhttp3.mockwebserver.SocketPolicy;

/**
 * Mock HTTP test (MockWebServer) cho {@code POST /api/v1/users} (cấp tài khoản STUDENT) — KHÔNG phải Backend thật.
 * JSON lấy theo {@code UserController/UserResponse/ErrorCode} của Backend.
 */
public class RemoteUserAccountRepositoryTest {
    private static final String ADMIN_AUTH = CredentialStore.basic("demo-admin", "pw");
    static final String USER_275 = "{\"data\":{\"id\":275,\"username\":\"b21dccn002\",\"role\":\"STUDENT\",\"status\":\"ACTIVE\","
            + "\"studentId\":147,\"lastLoginAt\":null,\"createdAt\":\"2026-12-04T10:00:00Z\"}}";
    private static final String STUDENT_147_LINKED = BackendJson.STUDENT_147.replace("\"userId\":null", "\"userId\":275");

    private MockWebServer server;
    private RemoteUserAccountRepository repo;
    private RemoteStudentRepository students;
    private final AtomicInteger sessionRejected = new AtomicInteger();

    @Before
    public void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        CredentialStore store = new CredentialStore();
        store.set(ADMIN_AUTH);
        ApiService api = ApiClient.create(server.url("/").toString(), store);
        RemoteCalls calls = new RemoteCalls(sessionRejected::incrementAndGet);
        repo = new RemoteUserAccountRepository(api, calls);
        students = new RemoteStudentRepository(api, calls);
    }

    @After
    public void tearDown() throws IOException { server.shutdown(); }

    private Result<StudentAccount> create(long studentId, String username, char[] pw) throws InterruptedException {
        Await<StudentAccount> a = new Await<>();
        repo.createStudentAccount(studentId, username, pw, a);
        return a.get();
    }

    @Test
    public void create201_postsStudentRole_withStudentId_andBasicAuth_wipesCallerPassword() throws Exception {
        server.enqueue(json(201, USER_275));
        char[] pw = "Init-Pass#2026".toCharArray();
        Result<StudentAccount> r = create(147, "b21dccn002", pw);

        assertTrue(r.isOk());
        assertEquals(275, r.data.userId);
        assertEquals("b21dccn002", r.data.username);
        assertEquals("STUDENT", r.data.role);
        assertEquals("ACTIVE", r.data.status);
        assertEquals(Long.valueOf(147), r.data.studentId);
        for (char c : pw) assertEquals('\0', c);

        RecordedRequest req = server.takeRequest();
        assertEquals("POST", req.getMethod());
        assertEquals("/api/v1/users", req.getPath());
        assertEquals(ADMIN_AUTH, req.getHeader("Authorization"));
        JsonObject body = JsonParser.parseString(req.getBody().readUtf8()).getAsJsonObject();
        assertEquals(4, body.size());
        assertEquals("b21dccn002", body.get("username").getAsString());
        assertEquals("Init-Pass#2026", body.get("password").getAsString());
        assertEquals("STUDENT", body.get("role").getAsString());
        assertEquals(147, body.get("studentId").getAsLong());
    }

    @Test
    public void duplicateUsername409() throws Exception {
        server.enqueue(json(409, BackendJson.error("USERNAME_ALREADY_EXISTS", "Username already exists")));
        Result<StudentAccount> r = create(147, "student001", "password1".toCharArray());
        assertEquals(409, r.httpStatus);
        assertEquals("USERNAME_ALREADY_EXISTS", r.code);
        assertEquals(0, sessionRejected.get());
    }

    @Test
    public void studentAlreadyLinked409() throws Exception {
        server.enqueue(json(409, BackendJson.error("STUDENT_ALREADY_LINKED", "Student profile is already linked to an account")));
        Result<StudentAccount> r = create(146, "other.name", "password1".toCharArray());
        assertEquals("STUDENT_ALREADY_LINKED", r.code);
    }

    @Test
    public void validation400_fieldErrors() throws Exception {
        server.enqueue(json(400, "{\"error\":{\"code\":\"VALIDATION_FAILED\",\"message\":\"Request validation failed\","
                + "\"requestId\":\"r1\",\"fieldErrors\":[{\"field\":\"username\",\"message\":\"must be 3-80 characters: letters, digits, '.', '_' or '-'\"},"
                + "{\"field\":\"password\",\"message\":\"must be between 8 and 72 characters\"}]}}"));
        Result<StudentAccount> r = create(147, "ab", "short".toCharArray());
        assertEquals(400, r.httpStatus);
        assertEquals("VALIDATION_FAILED", r.code);
        assertTrue(r.fieldErrors.containsKey("username"));
        assertTrue(r.fieldErrors.containsKey("password"));
    }

    @Test
    public void adminSessionRejected401_expiresSession() throws Exception {
        server.enqueue(BackendJson.unauthorized("UNAUTHORIZED", "Authentication required"));
        Result<StudentAccount> r = create(147, "b21dccn002", "password1".toCharArray());
        assertEquals(401, r.httpStatus);
        assertEquals(1, sessionRejected.get());
    }

    @Test
    public void networkDrop_afterPost_isNotRetriedByOkHttp() throws Exception {
        server.enqueue(json(201, USER_275).setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST));
        server.enqueue(json(201, USER_275)); // không được dùng: POST one-shot
        Result<StudentAccount> r = create(147, "b21dccn002", "password1".toCharArray());
        assertEquals(Result.NETWORK, r.code);
        assertEquals(1, server.getRequestCount());
    }

    // ---------- StudentAccountFlow + repository thật trên MockWebServer ----------

    private static void await(CountDownLatch l) throws InterruptedException {
        if (!l.await(10, TimeUnit.SECONDS)) throw new AssertionError("flow không kết thúc trong 10s");
    }

    /** Mở màn hình: GET hồ sơ chưa liên kết → EDITING (1 request đã tiêu thụ). */
    private StudentAccountFlow editingFlow() throws Exception {
        server.enqueue(json(200, "{\"data\":" + BackendJson.STUDENT_147 + "}"));
        StudentAccountFlow f = new StudentAccountFlow(147, repo, students);
        CountDownLatch l = new CountDownLatch(1);
        f.setListener(() -> { if (f.state() == StudentAccountFlow.State.EDITING) l.countDown(); });
        f.load();
        await(l);
        assertNull(f.student().userId);
        assertEquals("GET", server.takeRequest().getMethod());
        return f;
    }

    /** Chờ flow tới một trong các trạng thái kết thúc. */
    private static CountDownLatch until(StudentAccountFlow f, StudentAccountFlow.State... terminal) {
        CountDownLatch done = new CountDownLatch(1);
        f.setListener(() -> { for (StudentAccountFlow.State t : terminal) if (f.state() == t) done.countDown(); });
        return done;
    }

    @Test
    public void flow_load_post201_created_exactlyOnePost() throws Exception {
        StudentAccountFlow f = editingFlow();
        server.enqueue(json(201, USER_275));
        CountDownLatch done = until(f, StudentAccountFlow.State.CREATED, StudentAccountFlow.State.REJECTED);
        assertTrue(f.submit("b21dccn002", "password1".toCharArray(), "password1".toCharArray()));
        await(done);
        assertEquals(StudentAccountFlow.State.CREATED, f.state());
        assertEquals(275, f.account().userId);
        assertEquals(1, f.posts());
        assertEquals("POST", server.takeRequest().getMethod());
        assertEquals(2, server.getRequestCount());
    }

    @Test
    public void flow_networkDrop_thenProfileLinked_isLinked_noSecondPost() throws Exception {
        StudentAccountFlow f = editingFlow();
        server.enqueue(json(201, USER_275).setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST));
        server.enqueue(json(200, "{\"data\":" + STUDENT_147_LINKED + "}"));
        CountDownLatch done = until(f, StudentAccountFlow.State.LINKED, StudentAccountFlow.State.REJECTED,
                StudentAccountFlow.State.UNCERTAIN);
        assertTrue(f.submit("b21dccn002", "password1".toCharArray(), "password1".toCharArray()));
        await(done);
        assertEquals(StudentAccountFlow.State.LINKED, f.state());
        assertTrue(f.linkedAfterUncertain());
        assertEquals("POST", server.takeRequest().getMethod());
        RecordedRequest check = server.takeRequest();
        assertEquals("GET", check.getMethod());
        assertEquals("/api/v1/students/147", check.getPath());
        assertEquals(3, server.getRequestCount());
        assertFalse(f.canSubmit());
    }

    @Test
    public void flow_server500_thenProfileUnlinked_allowsManualRetry() throws Exception {
        StudentAccountFlow f = editingFlow();
        server.enqueue(json(500, BackendJson.error("INTERNAL_ERROR", "Unexpected error")));
        server.enqueue(json(200, "{\"data\":" + BackendJson.STUDENT_147 + "}"));
        CountDownLatch done = until(f, StudentAccountFlow.State.LINKED, StudentAccountFlow.State.REJECTED,
                StudentAccountFlow.State.UNCERTAIN);
        assertTrue(f.submit("b21dccn002", "password1".toCharArray(), "password1".toCharArray()));
        await(done);
        assertEquals(StudentAccountFlow.State.REJECTED, f.state());
        assertTrue(f.canSubmit());
        assertEquals(1, f.posts());
        assertEquals(3, server.getRequestCount()); // GET + POST + GET, không tự POST lại
    }

    @Test
    public void flow_duplicateUsername_showsFieldError_noRecheck() throws Exception {
        StudentAccountFlow f = editingFlow();
        server.enqueue(json(409, BackendJson.error("USERNAME_ALREADY_EXISTS", "Username already exists")));
        CountDownLatch done = until(f, StudentAccountFlow.State.REJECTED, StudentAccountFlow.State.CHECKING);
        assertTrue(f.submit("student001", "password1".toCharArray(), "password1".toCharArray()));
        await(done);
        assertEquals(StudentAccountFlow.State.REJECTED, f.state());
        assertEquals("Tên đăng nhập đã tồn tại", f.fieldErrors().get(StudentAccountFlow.F_USERNAME));
        assertEquals(2, server.getRequestCount());
    }
}
