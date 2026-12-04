package com.smartlibrary.app.viewmodel;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.smartlibrary.app.model.Page;
import com.smartlibrary.app.model.Reader;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.StudentAccount;
import com.smartlibrary.app.model.StudentQuery;
import com.smartlibrary.app.repository.ReaderRepository;
import com.smartlibrary.app.repository.RepoCallback;
import com.smartlibrary.app.repository.UserAccountRepository;
import com.smartlibrary.app.viewmodel.StudentAccountFlow.State;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Unit test thuần cho cấp tài khoản STUDENT (repository giả, callback do test điều khiển). Không có request thật. */
public class StudentAccountFlowTest {
    static final class FakeAccounts implements UserAccountRepository {
        final List<RepoCallback<StudentAccount>> pending = new ArrayList<>();
        final List<String> usernames = new ArrayList<>();
        final List<char[]> passwords = new ArrayList<>();
        final List<Long> studentIds = new ArrayList<>();

        @Override
        public void createStudentAccount(long studentId, String username, char[] password, RepoCallback<StudentAccount> cb) {
            studentIds.add(studentId);
            usernames.add(username);
            passwords.add(password);
            pending.add(cb);
        }

        void answer(Result<StudentAccount> r) { pending.get(pending.size() - 1).onResult(r); }
    }

    static final class FakeStudents implements ReaderRepository {
        final List<RepoCallback<Reader>> gets = new ArrayList<>();

        @Override public void list(String q, String f, RepoCallback<List<Reader>> cb) { cb.onResult(Result.ok(Collections.emptyList())); }
        @Override public void search(StudentQuery q, RepoCallback<Page<Reader>> cb) { throw new AssertionError(); }
        @Override public void get(String id, RepoCallback<Reader> cb) { gets.add(cb); }
        @Override public void me(RepoCallback<Reader> cb) { throw new AssertionError(); }
        @Override public void create(Reader r, RepoCallback<Reader> cb) { throw new AssertionError("không tạo hồ sơ"); }
        @Override public void update(String id, Reader c, RepoCallback<Reader> cb) { throw new AssertionError(); }

        void answer(Result<Reader> r) { gets.get(gets.size() - 1).onResult(r); }
    }

    private FakeAccounts accounts;
    private FakeStudents students;
    private StudentAccountFlow flow;
    private int changes;

    private static Reader student(Long userId) {
        Reader r = new Reader();
        r.id = "147";
        r.studentCode = "M2ACC01";
        r.fullName = "Sinh Viên Tài Khoản";
        r.userId = userId;
        return r;
    }

    private static <T> Result<T> http(int status, String code) { return Result.httpFail(status, code, code, null); }

    private static StudentAccount created() { return new StudentAccount(275, "m2acc01", "STUDENT", "ACTIVE", 147L); }

    @Before
    public void setUp() {
        accounts = new FakeAccounts();
        students = new FakeStudents();
        flow = new StudentAccountFlow(147, accounts, students);
        flow.setListener(() -> changes++);
    }

    private void loadUnlinked() {
        flow.load();
        assertEquals(State.LOADING, flow.state());
        students.answer(Result.ok(student(null)));
        assertEquals(State.EDITING, flow.state());
    }

    private boolean submit(String user, String pw, String confirm) {
        return flow.submit(user, pw.toCharArray(), confirm.toCharArray());
    }

    @Test
    public void load_linkedProfile_showsLinked_noForm() {
        flow.load();
        students.answer(Result.ok(student(275L)));
        assertEquals(State.LINKED, flow.state());
        assertFalse(flow.canSubmit());
        assertFalse(submit("m2acc01", "password1", "password1"));
        assertTrue(accounts.pending.isEmpty());
    }

    @Test
    public void load_failure_isLoadFailed() {
        flow.load();
        students.answer(Result.fail(Result.NETWORK, "offline"));
        assertEquals(State.LOAD_FAILED, flow.state());
        assertFalse(flow.canSubmit());
    }

    @Test
    public void success_sendsOnce_withTrimmedUsername_andWipesInputs() {
        loadUnlinked();
        char[] pw = "password1".toCharArray(), confirm = "password1".toCharArray();
        assertTrue(flow.submit("  m2acc01 ", pw, confirm));
        for (char c : pw) assertEquals('\0', c);
        for (char c : confirm) assertEquals('\0', c);
        assertEquals("m2acc01", accounts.usernames.get(0));
        assertEquals(Long.valueOf(147), accounts.studentIds.get(0));
        assertEquals("password1", new String(accounts.passwords.get(0))); // bản sao cho repository (repository ghi đè)
        assertEquals(State.SENDING, flow.state());
        assertFalse(submit("m2acc01", "password1", "password1")); // không gửi chồng
        assertEquals(1, accounts.pending.size());
        accounts.answer(Result.ok(created()));
        assertEquals(State.CREATED, flow.state());
        assertEquals(275, flow.account().userId);
        assertEquals(Long.valueOf(275), flow.student().userId); // thẻ thông tin cập nhật "Đã có tài khoản"
        assertFalse(submit("m2acc01", "password1", "password1"));
        assertEquals(1, flow.posts());
    }

    @Test
    public void clientValidation_blocksRequest() {
        loadUnlinked();
        assertFalse(submit("ab", "short", "short"));
        Map<String, String> e = flow.fieldErrors();
        assertTrue(e.containsKey(StudentAccountFlow.F_USERNAME));
        assertTrue(e.containsKey(StudentAccountFlow.F_PASSWORD));
        assertFalse(submit("good.name", "password1", "password2"));
        assertTrue(flow.fieldErrors().containsKey(StudentAccountFlow.F_CONFIRM));
        assertFalse(submit("bad name!", "password1", "password1"));
        assertTrue(flow.fieldErrors().containsKey(StudentAccountFlow.F_USERNAME));
        assertTrue(accounts.pending.isEmpty());
        assertEquals(State.EDITING, flow.state());
    }

    @Test
    public void validate_passwordByteLimit_matchesBackendBcrypt72() {
        char[] ascii72 = new char[72];
        java.util.Arrays.fill(ascii72, 'a');
        assertTrue(StudentAccountFlow.validate("abc", ascii72, ascii72.clone()).isEmpty());
        char[] viet = new char[25]; // 'Đ' = 2 byte UTF-8 → 50; + "😀" ×6 = 24 byte → 74 > 72
        java.util.Arrays.fill(viet, 'Đ');
        String s = new String(viet) + "😀😀😀😀😀😀";
        assertEquals(74, StudentAccountFlow.utf8Length(s.toCharArray()));
        assertTrue(StudentAccountFlow.validate("abc", s.toCharArray(), s.toCharArray()).containsKey(StudentAccountFlow.F_PASSWORD));
    }

    @Test
    public void duplicateUsername409_isRejected_fieldError_thenRetryAllowed() {
        loadUnlinked();
        submit("student001", "password1", "password1");
        accounts.answer(http(409, "USERNAME_ALREADY_EXISTS"));
        assertEquals(State.REJECTED, flow.state());
        assertEquals("Tên đăng nhập đã tồn tại", flow.fieldErrors().get(StudentAccountFlow.F_USERNAME));
        assertTrue(students.gets.size() == 1); // không đọc lại hồ sơ: lỗi xác định
        assertTrue(submit("m2acc01", "password1", "password1"));
        assertEquals(2, accounts.pending.size());
    }

    @Test
    public void studentAlreadyLinked409_isLinked() {
        loadUnlinked();
        submit("m2acc01", "password1", "password1");
        accounts.answer(http(409, "STUDENT_ALREADY_LINKED"));
        assertEquals(State.LINKED, flow.state());
        assertFalse(flow.linkedAfterUncertain());
        assertFalse(flow.canSubmit());
    }

    @Test
    public void validation400_mapsBackendFieldErrors() {
        loadUnlinked();
        submit("m2acc01", "password1", "password1");
        Map<String, String> fe = new java.util.LinkedHashMap<>();
        fe.put("username", "Sai định dạng");
        fe.put("role", "ignored");
        accounts.answer(Result.httpFail(400, "VALIDATION_FAILED", "Request validation failed", fe));
        assertEquals(State.REJECTED, flow.state());
        assertEquals("Sai định dạng", flow.fieldErrors().get("username"));
        assertNull(flow.fieldErrors().get("role"));
    }

    @Test
    public void networkFailure_readsProfile_linked_meansCreated_noResend() {
        loadUnlinked();
        submit("m2acc01", "password1", "password1");
        accounts.answer(Result.fail(Result.NETWORK, "timeout"));
        assertEquals(State.CHECKING, flow.state());
        assertEquals(2, students.gets.size());
        students.answer(Result.ok(student(275L)));
        assertEquals(State.LINKED, flow.state());
        assertTrue(flow.linkedAfterUncertain());
        assertEquals(1, accounts.pending.size());
    }

    @Test
    public void networkFailure_profileStillUnlinked_allowsManualRetryOnly() {
        loadUnlinked();
        submit("m2acc01", "password1", "password1");
        accounts.answer(http(503, "SERVICE_UNAVAILABLE"));
        students.answer(Result.ok(student(null)));
        assertEquals(State.REJECTED, flow.state());
        assertEquals(1, accounts.pending.size()); // không tự gửi lại
        assertTrue(flow.canSubmit());
    }

    @Test
    public void networkFailure_profileUnreadable_isUncertain_blocksSubmit_untilRecheck() {
        loadUnlinked();
        submit("m2acc01", "password1", "password1");
        accounts.answer(Result.fail(Result.NETWORK, "timeout"));
        students.answer(Result.fail(Result.NETWORK, "timeout"));
        assertEquals(State.UNCERTAIN, flow.state());
        assertFalse(flow.canSubmit());
        assertFalse(submit("m2acc01", "password1", "password1"));
        assertTrue(flow.recheck());
        assertFalse(flow.recheck()); // không đọc chồng
        students.answer(Result.ok(student(275L)));
        assertEquals(State.LINKED, flow.state());
        assertEquals(1, accounts.pending.size());
    }

    @Test
    public void listenerFiresOnEveryTransition() {
        loadUnlinked();
        int before = changes;
        submit("m2acc01", "password1", "password1");
        accounts.answer(Result.ok(created()));
        assertTrue(changes >= before + 2);
    }
}
