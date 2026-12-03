package com.smartlibrary.app.repository.remote;

import static com.smartlibrary.app.repository.remote.BackendJson.json;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.smartlibrary.app.model.Page;
import com.smartlibrary.app.model.Reader;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.Role;
import com.smartlibrary.app.model.StudentQuery;
import com.smartlibrary.app.model.UserAccount;
import com.smartlibrary.app.network.ApiClient;
import com.smartlibrary.app.network.ApiService;
import com.smartlibrary.app.network.CredentialStore;
import com.smartlibrary.app.utils.SessionManager;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;

import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

/** Mock HTTP test (MockWebServer) — KHÔNG phải kiểm thử với Backend thật. */
public class RemoteAuthRepositoryTest {
    private MockWebServer server;
    private CredentialStore store;
    private ApiService api;
    private RemoteAuthRepository auth;

    @Before
    public void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        store = new CredentialStore();
        api = ApiClient.create(server.url("/").toString(), store);
        SessionManager.get().end();
        auth = new RemoteAuthRepository(api, store, SessionManager.get());
    }

    @After
    public void tearDown() throws IOException {
        SessionManager.get().end();
        server.shutdown();
    }

    private Result<UserAccount> login(String user, String pw) throws InterruptedException {
        Await<UserAccount> a = new Await<>();
        // Truyền vai trò "sai" để chứng minh bản Remote bỏ qua lựa chọn của client.
        auth.login(user, pw, Role.USER, a);
        return a.get();
    }

    @Test
    public void adminLogin_usesBasicAuthOnAuthMe_andRoleComesFromBackend() throws Exception {
        server.enqueue(json(200, BackendJson.ADMIN_ME));
        Result<UserAccount> r = login("demo-admin", "s3cret-Pw");

        assertTrue(r.isOk());
        assertEquals(Role.ADMIN, r.data.role);
        assertEquals("demo-admin", r.data.loginId);
        assertEquals(Long.valueOf(274), r.data.userId);
        assertNull(r.data.studentId);
        assertTrue(r.data.remote);
        RecordedRequest req = server.takeRequest();
        assertEquals("GET", req.getMethod());
        assertEquals("/api/v1/auth/me", req.getPath());
        assertEquals(CredentialStore.basic("demo-admin", "s3cret-Pw"), req.getHeader("Authorization"));
        assertTrue(store.has());
        assertTrue(SessionManager.get().isAdmin());
        assertEquals(1, server.getRequestCount());
    }

    @Test
    public void studentLogin_loadsOwnProfileForDisplayName() throws Exception {
        server.enqueue(json(200, BackendJson.STUDENT_ME));
        server.enqueue(json(200, "{\"data\":" + BackendJson.STUDENT_146 + "}"));
        Result<UserAccount> r = login("student001", "pw");

        assertTrue(r.isOk());
        assertEquals(Role.USER, r.data.role);
        assertEquals("146", r.data.readerId);
        assertEquals(Long.valueOf(146), r.data.studentId);
        assertEquals("Nguyen Van An", r.data.displayName);
        assertTrue(SessionManager.get().isStudent());
        server.takeRequest();
        RecordedRequest profile = server.takeRequest();
        assertEquals("/api/v1/students/me", profile.getPath());
        assertEquals(CredentialStore.basic("student001", "pw"), profile.getHeader("Authorization"));
    }

    @Test
    public void studentLogin_profileMissing_stillLogsInWithUsername() throws Exception {
        server.enqueue(json(200, BackendJson.STUDENT_ME));
        server.enqueue(json(404, BackendJson.error("STUDENT_PROFILE_NOT_FOUND", "No student profile is linked to this account")));
        Result<UserAccount> r = login("student001", "pw");
        assertTrue(r.isOk());
        assertEquals("student001", r.data.displayName);
    }

    @Test
    public void wrongPassword_is401_andNothingIsStored() throws Exception {
        server.enqueue(BackendJson.unauthorized("INVALID_CREDENTIALS", "Invalid username or password"));
        Result<UserAccount> r = login("demo-admin", "wrong");

        assertFalse(r.isOk());
        assertEquals(401, r.httpStatus);
        assertEquals("INVALID_CREDENTIALS", r.code);
        assertEquals("Tên đăng nhập hoặc mật khẩu không đúng.", r.message);
        assertFalse(store.has());
        assertNull(SessionManager.get().user());
    }

    @Test
    public void lockedAccount_is401AccountLocked() throws Exception {
        server.enqueue(BackendJson.unauthorized("ACCOUNT_LOCKED", "Account is locked"));
        Result<UserAccount> r = login("student001", "pw");
        assertEquals("ACCOUNT_LOCKED", r.code);
        assertEquals(401, r.httpStatus);
        assertTrue(r.message.contains("khóa"));
        assertFalse(store.has());
    }

    @Test
    public void disabledAccount_is401AccountDisabled() throws Exception {
        server.enqueue(BackendJson.unauthorized("ACCOUNT_DISABLED", "Account is disabled"));
        Result<UserAccount> r = login("student001", "pw");
        assertEquals("ACCOUNT_DISABLED", r.code);
        assertTrue(r.message.contains("vô hiệu hóa"));
        assertFalse(store.has());
    }

    @Test
    public void nonActiveStatusInBody_isRejectedDefensively() throws Exception {
        server.enqueue(json(200, "{\"data\":{\"id\":1,\"username\":\"x\",\"role\":\"STUDENT\",\"status\":\"LOCKED\",\"studentId\":2}}"));
        Result<UserAccount> r = login("x", "pw");
        assertEquals("ACCOUNT_LOCKED", r.code);
        assertFalse(store.has());
        assertNull(SessionManager.get().user());
    }

    @Test
    public void roleMapping_backendToApp() {
        assertEquals(Role.ADMIN, Role.fromBackend("ADMIN"));
        assertEquals(Role.USER, Role.fromBackend("STUDENT"));
        assertNull(Role.fromBackend("USER"));
        assertNull(Role.fromBackend("admin"));
        assertNull(Role.fromBackend(null));
    }

    @Test
    public void unknownBackendRole_isRejected() throws Exception {
        server.enqueue(json(200, "{\"data\":{\"id\":1,\"username\":\"x\",\"role\":\"LIBRARIAN\",\"status\":\"ACTIVE\",\"studentId\":null}}"));
        Result<UserAccount> r = login("x", "pw");
        assertEquals(RemoteAuthRepository.UNSUPPORTED_ROLE, r.code);
        assertFalse(store.has());
    }

    @Test
    public void logout_clearsCredentials_andLaterRequestsCarryNoAuthorization() throws Exception {
        server.enqueue(json(200, BackendJson.ADMIN_ME));
        assertTrue(login("demo-admin", "pw").isOk());
        server.takeRequest();

        auth.logout();
        assertFalse(store.has());
        assertNull(SessionManager.get().user());

        server.enqueue(BackendJson.unauthorized("AUTHENTICATION_REQUIRED", "Authentication is required"));
        RemoteStudentRepository students = new RemoteStudentRepository(api, new RemoteCalls(null));
        Await<Page<Reader>> a = new Await<>();
        students.search(new StudentQuery(), a);
        Result<Page<Reader>> r = a.get();
        assertEquals(401, r.httpStatus);
        assertNull(server.takeRequest().getHeader("Authorization"));
    }

    @Test
    public void failedReLogin_dropsPreviousCredentials() throws Exception {
        server.enqueue(json(200, BackendJson.ADMIN_ME));
        assertTrue(login("demo-admin", "pw").isOk());
        server.enqueue(BackendJson.unauthorized("INVALID_CREDENTIALS", "Invalid username or password"));
        assertFalse(login("demo-admin", "wrong").isOk());
        assertFalse(store.has());
        assertNull(SessionManager.get().user());
    }

    @Test
    public void serverUnreachable_isNetworkError() throws Exception {
        String url = server.url("/").toString();
        server.shutdown();
        RemoteAuthRepository offline = new RemoteAuthRepository(ApiClient.create(url, store), store, SessionManager.get());
        Await<UserAccount> a = new Await<>();
        offline.login("demo-admin", "pw", null, a);
        Result<UserAccount> r = a.get();
        assertEquals(Result.NETWORK, r.code);
        assertEquals(0, r.httpStatus);
        assertFalse(store.has());
        server = new MockWebServer(); // để tearDown không lỗi
        server.start();
    }
}
