package com.smartlibrary.app.repository.remote;

import static com.smartlibrary.app.repository.remote.BackendJson.json;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.smartlibrary.app.model.Page;
import com.smartlibrary.app.model.Reader;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.StudentQuery;
import com.smartlibrary.app.network.ApiClient;
import com.smartlibrary.app.network.CredentialStore;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.HttpUrl;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

/** Mock HTTP test (MockWebServer) cho /api/v1/students — KHÔNG phải kiểm thử với Backend thật. */
public class RemoteStudentRepositoryTest {
    private static final String ADMIN_AUTH = CredentialStore.basic("demo-admin", "pw");

    private MockWebServer server;
    private RemoteStudentRepository repo;
    private final AtomicInteger sessionRejected = new AtomicInteger();

    @Before
    public void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        CredentialStore store = new CredentialStore();
        store.set(ADMIN_AUTH);
        repo = new RemoteStudentRepository(ApiClient.create(server.url("/").toString(), store),
                new RemoteCalls(sessionRejected::incrementAndGet));
    }

    @After
    public void tearDown() throws IOException { server.shutdown(); }

    private Result<Page<Reader>> search(StudentQuery q) throws InterruptedException {
        Await<Page<Reader>> a = new Await<>();
        repo.search(q, a);
        return a.get();
    }

    @Test
    public void search_parsesDataAndPage_andSendsQueryWithBasicAuth() throws Exception {
        server.enqueue(json(200, "{\"data\":[" + BackendJson.STUDENT_146 + "," + BackendJson.STUDENT_147 + "],"
                + "\"page\":{\"number\":0,\"size\":10,\"totalElements\":12,\"totalPages\":2}}"));
        StudentQuery q = new StudentQuery();
        q.keyword = "nguyen";
        q.hasAccount = true;
        q.size = 10;
        q.sort = "fullName,asc";
        Result<Page<Reader>> r = search(q);

        assertTrue(r.isOk());
        assertEquals(2, r.data.items.size());
        assertEquals(12, r.data.totalElements);
        assertEquals(2, r.data.totalPages);
        assertTrue(r.data.hasNext());
        Reader first = r.data.items.get(0);
        assertEquals("146", first.id);
        assertEquals("B21DCCN001", first.studentCode);
        assertEquals("2003-04-05", first.dateOfBirth);
        assertEquals("D21CQAT01", first.classDepartment);
        assertEquals(Long.valueOf(275), first.userId);
        assertNull(r.data.items.get(1).userId);

        RecordedRequest req = server.takeRequest();
        HttpUrl url = req.getRequestUrl();
        assertEquals("GET", req.getMethod());
        assertEquals("/api/v1/students", url.encodedPath());
        assertEquals("nguyen", url.queryParameter("keyword"));
        assertEquals("true", url.queryParameter("hasAccount"));
        assertEquals("0", url.queryParameter("page"));
        assertEquals("10", url.queryParameter("size"));
        assertEquals("fullName,asc", url.queryParameter("sort"));
        assertNull(url.queryParameter("classDepartment"));
        assertEquals(ADMIN_AUTH, req.getHeader("Authorization"));
    }

    @Test
    public void search_secondPage_requestsPageOne_andDetectsLastPage() throws Exception {
        server.enqueue(json(200, "{\"data\":[" + BackendJson.STUDENT_147 + "],"
                + "\"page\":{\"number\":1,\"size\":10,\"totalElements\":11,\"totalPages\":2}}"));
        StudentQuery q = new StudentQuery();
        q.page = 1;
        q.size = 10;
        Result<Page<Reader>> r = search(q);
        assertTrue(r.isOk());
        assertEquals(1, r.data.number);
        assertFalse(r.data.hasNext());
        assertEquals("1", server.takeRequest().getRequestUrl().queryParameter("page"));
    }

    @Test
    public void search_blankKeyword_isNotSent_andEmptyResultIsOk() throws Exception {
        server.enqueue(json(200, "{\"data\":[],\"page\":{\"number\":0,\"size\":20,\"totalElements\":0,\"totalPages\":0}}"));
        StudentQuery q = new StudentQuery();
        q.keyword = "   ";
        q.hasAccount = false;
        Result<Page<Reader>> r = search(q);
        assertTrue(r.isOk());
        assertTrue(r.data.items.isEmpty());
        assertFalse(r.data.hasNext());
        HttpUrl url = server.takeRequest().getRequestUrl();
        assertNull(url.queryParameter("keyword"));
        assertEquals("false", url.queryParameter("hasAccount"));
    }

    @Test
    public void search_sortOutsideBackendWhitelist_isRejectedWithoutRequest() throws Exception {
        StudentQuery q = new StudentQuery();
        q.sort = "userId,desc";
        Result<Page<Reader>> r = search(q);
        assertEquals(RemoteStudentRepository.INVALID_SORT, r.code);
        assertEquals(0, server.getRequestCount());
        assertTrue(StudentQuery.isValidSort("createdAt,desc"));
        assertTrue(StudentQuery.isValidSort("studentCode"));
        assertFalse(StudentQuery.isValidSort("fullName,up"));
    }

    @Test
    public void search_backendInvalidSort400_isParsed() throws Exception {
        server.enqueue(json(400, BackendJson.error("INVALID_SORT", "Cannot sort by 'x'")));
        Result<Page<Reader>> r = search(new StudentQuery());
        assertEquals("INVALID_SORT", r.code);
        assertEquals(400, r.httpStatus);
    }

    @Test
    public void create_201_postsOnlyProvidedFields() throws Exception {
        server.enqueue(json(201, "{\"data\":" + BackendJson.STUDENT_146 + "}"));
        Reader in = new Reader();
        in.studentCode = "B21DCCN001";
        in.fullName = "Nguyen Van An";
        in.dateOfBirth = "2003-04-05";
        in.classDepartment = "D21CQAT01";
        in.avatarUrl = null;
        Await<Reader> a = new Await<>();
        repo.create(in, a);
        Result<Reader> r = a.get();

        assertTrue(r.isOk());
        assertEquals("146", r.data.id);
        RecordedRequest req = server.takeRequest();
        assertEquals("POST", req.getMethod());
        assertEquals("/api/v1/students", req.getPath());
        JsonObject body = JsonParser.parseString(req.getBody().readUtf8()).getAsJsonObject();
        assertEquals("B21DCCN001", body.get("studentCode").getAsString());
        assertEquals("Nguyen Van An", body.get("fullName").getAsString());
        assertEquals("2003-04-05", body.get("dateOfBirth").getAsString());
        assertEquals("D21CQAT01", body.get("classDepartment").getAsString());
        assertFalse(body.has("avatarUrl"));
        assertFalse(body.has("id"));
    }

    @Test
    public void create_duplicateStudentCode_is409() throws Exception {
        server.enqueue(json(409, BackendJson.error("STUDENT_CODE_ALREADY_EXISTS", "Student code already exists")));
        Reader in = new Reader();
        in.studentCode = "B21DCCN001";
        in.fullName = "Nguyen Van An";
        Await<Reader> a = new Await<>();
        repo.create(in, a);
        Result<Reader> r = a.get();
        assertEquals(409, r.httpStatus);
        assertEquals("STUDENT_CODE_ALREADY_EXISTS", r.code);
        assertEquals("MSSV đã tồn tại.", r.message);
    }

    @Test
    public void create_validationError400_exposesTranslatedFieldErrors() throws Exception {
        server.enqueue(json(400, "{\"error\":{\"code\":\"VALIDATION_FAILED\",\"message\":\"Request validation failed\","
                + "\"requestId\":\"9467f675\",\"fieldErrors\":[{\"field\":\"dateOfBirth\",\"message\":\"must be a past date\"},"
                + "{\"field\":\"fullName\",\"message\":\"must not be blank\"},"
                + "{\"field\":\"studentCode\",\"message\":\"must be 4-12 letters or digits\"}]}}"));
        Reader in = new Reader();
        in.studentCode = "x";
        Await<Reader> a = new Await<>();
        repo.create(in, a);
        Result<Reader> r = a.get();
        assertEquals(400, r.httpStatus);
        assertEquals("VALIDATION_FAILED", r.code);
        assertEquals(3, r.fieldErrors.size());
        assertEquals("Phải là ngày trong quá khứ", r.fieldErrors.get("dateOfBirth"));
        assertEquals("Không được để trống", r.fieldErrors.get("fullName"));
        assertEquals("Gồm 4–12 chữ cái hoặc chữ số", r.fieldErrors.get("studentCode"));
    }

    @Test
    public void get_unknownStudent_is404() throws Exception {
        server.enqueue(json(404, BackendJson.error("STUDENT_NOT_FOUND", "Student not found")));
        Await<Reader> a = new Await<>();
        repo.get("999999", a);
        Result<Reader> r = a.get();
        assertEquals(404, r.httpStatus);
        assertEquals("STUDENT_NOT_FOUND", r.code);
        assertEquals("/api/v1/students/999999", server.takeRequest().getPath());
    }

    @Test
    public void studentCallingAdminApi_is403_withoutEndingSession() throws Exception {
        server.enqueue(json(403, BackendJson.error("ACCESS_DENIED", "You do not have permission to access this resource")));
        Result<Page<Reader>> r = search(new StudentQuery());
        assertEquals(403, r.httpStatus);
        assertEquals("ACCESS_DENIED", r.code);
        assertEquals(0, sessionRejected.get());
    }

    @Test
    public void rejectedCredentialsMidSession_401_endsSession() throws Exception {
        server.enqueue(BackendJson.unauthorized("ACCOUNT_LOCKED", "Account is locked"));
        Result<Page<Reader>> r = search(new StudentQuery());
        assertEquals("ACCOUNT_LOCKED", r.code);
        assertEquals(1, sessionRejected.get());
    }

    @Test
    public void me_returnsAuthenticatedStudentsOwnProfile() throws Exception {
        server.enqueue(json(200, "{\"data\":" + BackendJson.STUDENT_146 + "}"));
        Await<Reader> a = new Await<>();
        repo.me(a);
        Result<Reader> r = a.get();
        assertTrue(r.isOk());
        assertEquals("B21DCCN001", r.data.studentCode);
        assertEquals("Nguyen Van An", r.data.fullName);
        RecordedRequest req = server.takeRequest();
        assertEquals("/api/v1/students/me", req.getPath());
        assertEquals(ADMIN_AUTH, req.getHeader("Authorization"));
    }

    @Test
    public void update_usesPatch_andSendsOnlyChangedFields() throws Exception {
        server.enqueue(json(200, "{\"data\":" + BackendJson.STUDENT_146.replace("D21CQAT01", "D21CQAT02") + "}"));
        Reader changes = new Reader();
        changes.classDepartment = "D21CQAT02";
        changes.studentCode = "SHOULD-NOT-BE-SENT";
        Await<Reader> a = new Await<>();
        repo.update("146", changes, a);
        Result<Reader> r = a.get();
        assertTrue(r.isOk());
        assertEquals("D21CQAT02", r.data.classDepartment);
        RecordedRequest req = server.takeRequest();
        assertEquals("PATCH", req.getMethod());
        assertEquals("/api/v1/students/146", req.getPath());
        assertEquals("{\"classDepartment\":\"D21CQAT02\"}", req.getBody().readUtf8());
    }

    @Test
    public void serverError500_messageCarriesRequestId_andNonJsonBodyFallsBackToHttpCode() throws Exception {
        server.enqueue(json(500, BackendJson.error("INTERNAL_ERROR", "Internal server error")));
        Result<Page<Reader>> r = search(new StudentQuery());
        assertEquals("INTERNAL_ERROR", r.code);
        assertTrue(r.message.contains("105c2bb1-d051-43c8-b319-c7cfb8a1973e"));

        server.enqueue(new okhttp3.mockwebserver.MockResponse().setResponseCode(502).setBody("<html>Bad Gateway</html>"));
        Result<Page<Reader>> r2 = search(new StudentQuery());
        assertEquals("HTTP_502", r2.code);
        assertEquals(502, r2.httpStatus);
    }

    @Test
    public void successWithoutData_isBadResponse() throws Exception {
        server.enqueue(json(200, "{}"));
        Await<Reader> a = new Await<>();
        repo.me(a);
        assertEquals(Result.BAD_RESPONSE, a.get().code);
    }
}
