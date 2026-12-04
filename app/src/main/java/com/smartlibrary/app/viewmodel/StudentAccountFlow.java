package com.smartlibrary.app.viewmodel;

import androidx.annotation.Nullable;

import com.smartlibrary.app.model.Reader;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.StudentAccount;
import com.smartlibrary.app.repository.ReaderRepository;
import com.smartlibrary.app.repository.UserAccountRepository;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Cấp tài khoản STUDENT cho một hồ sơ sinh viên ({@code POST /api/v1/users}). Java thuần → unit test được.
 * <ul>
 *   <li>Role luôn STUDENT (body cố định) — không tạo được ADMIN từ luồng này.</li>
 *   <li>Mật khẩu chỉ ở {@code char[]}, bị ghi đè ngay sau khi kiểm/gửi; không giữ trong flow, không log.</li>
 *   <li>Một request ghi tại một thời điểm; không tự gửi lại. Lỗi chưa xác định (mất mạng, 5xx) → chỉ ĐỌC lại hồ sơ
 *       ({@code GET /students/{id}}) để biết đã liên kết tài khoản chưa. Backend tạo tài khoản + liên kết trong một
 *       transaction và mỗi hồ sơ chỉ liên kết một tài khoản ({@code STUDENT_ALREADY_LINKED}), nên gửi lại do người
 *       dùng chủ động không thể tạo tài khoản thứ hai cho cùng sinh viên.</li>
 * </ul>
 */
public final class StudentAccountFlow {
    public enum State {
        /** Đang tải hồ sơ để biết đã có tài khoản chưa. */
        LOADING,
        /** Chưa có tài khoản, đang nhập. */
        EDITING,
        SENDING,
        /** Backend trả lỗi xác định (trùng username, validation…) → sửa rồi gửi lại. */
        REJECTED,
        /** Kết quả chưa xác định → đang đọc lại hồ sơ. */
        CHECKING,
        /** Không đọc được hồ sơ sau lỗi chưa xác định → chỉ cho "Kiểm tra lại", không cho gửi. */
        UNCERTAIN,
        /** Vừa cấp thành công (201). */
        CREATED,
        /** Hồ sơ đã có tài khoản (từ trước, hoặc xác nhận sau lỗi chưa xác định). */
        LINKED,
        /** Không tải được hồ sơ ban đầu. */
        LOAD_FAILED
    }

    public interface Listener { void onChanged(); }

    public static final String F_USERNAME = "username";
    public static final String F_PASSWORD = "password";
    public static final String F_CONFIRM = "confirm";

    private static final Pattern USERNAME = Pattern.compile("^[A-Za-z0-9._-]{3,80}$");
    public static final int PASSWORD_MIN = 8;
    public static final int PASSWORD_MAX_BYTES = 72;

    private final long studentId;
    private final UserAccountRepository accounts;
    private final ReaderRepository students;
    @Nullable private Listener listener;

    private State state = State.LOADING;
    @Nullable private Reader student;
    @Nullable private StudentAccount account;
    @Nullable private Result<?> lastError;
    /** true nếu LINKED được xác nhận bằng cách đọc lại hồ sơ sau lỗi chưa xác định. */
    private boolean linkedAfterUncertain;
    private Map<String, String> fieldErrors = Collections.emptyMap();
    private int posts;

    public StudentAccountFlow(long studentId, UserAccountRepository accounts, ReaderRepository students) {
        this.studentId = studentId;
        this.accounts = accounts;
        this.students = students;
    }

    public void setListener(@Nullable Listener l) { listener = l; }

    public State state() { return state; }

    @Nullable public Reader student() { return student; }

    @Nullable public StudentAccount account() { return account; }

    @Nullable public Result<?> lastError() { return lastError; }

    public boolean linkedAfterUncertain() { return linkedAfterUncertain; }

    public Map<String, String> fieldErrors() { return fieldErrors; }

    /** Số lần POST đã gửi (test/quan sát). */
    public int posts() { return posts; }

    public boolean canSubmit() { return state == State.EDITING || state == State.REJECTED; }

    /** Tải hồ sơ (GET /students/{id}) để biết trạng thái tài khoản. */
    public void load() {
        if (state == State.SENDING || state == State.CHECKING) return;
        state = State.LOADING;
        changed();
        students.get(String.valueOf(studentId), r -> {
            if (!r.isOk()) { lastError = r; state = State.LOAD_FAILED; changed(); return; }
            student = r.data;
            state = r.data.userId != null ? State.LINKED : State.EDITING;
            changed();
        });
    }

    /**
     * Kiểm tra phía client theo ràng buộc Backend ({@code CreateUserRequest}). Không giữ tham chiếu mật khẩu.
     * @return lỗi theo trường; rỗng = hợp lệ.
     */
    public static Map<String, String> validate(@Nullable String username, char[] password, char[] confirm) {
        Map<String, String> e = new LinkedHashMap<>();
        String u = username == null ? "" : username.trim();
        if (u.isEmpty()) e.put(F_USERNAME, "Nhập tên đăng nhập");
        else if (!USERNAME.matcher(u).matches()) e.put(F_USERNAME, "3–80 ký tự: chữ cái, chữ số, '.', '_' hoặc '-'");
        if (password.length < PASSWORD_MIN) e.put(F_PASSWORD, "Mật khẩu tối thiểu " + PASSWORD_MIN + " ký tự");
        else if (utf8Length(password) > PASSWORD_MAX_BYTES) e.put(F_PASSWORD, "Mật khẩu quá dài (tối đa 72 byte UTF-8)");
        if (!Arrays.equals(password, confirm)) e.put(F_CONFIRM, "Mật khẩu nhập lại không khớp");
        return e;
    }

    static int utf8Length(char[] s) {
        int n = 0;
        for (int i = 0; i < s.length; i++) {
            char c = s[i];
            if (c < 0x80) n += 1;
            else if (c < 0x800) n += 2;
            else if (Character.isHighSurrogate(c) && i + 1 < s.length && Character.isLowSurrogate(s[i + 1])) { n += 4; i++; }
            else n += 3;
        }
        return n;
    }

    /**
     * Gửi đúng MỘT {@code POST /api/v1/users} nếu hợp lệ. {@code password} và {@code confirm} luôn bị ghi đè.
     * @return true nếu đã gửi.
     */
    public boolean submit(@Nullable String username, char[] password, char[] confirm) {
        try {
            if (!canSubmit()) return false;
            Map<String, String> errors = validate(username, password, confirm);
            if (!errors.isEmpty()) {
                fieldErrors = errors;
                lastError = null;
                changed();
                return false;
            }
            fieldErrors = Collections.emptyMap();
            lastError = null;
            state = State.SENDING;
            posts++;
            char[] copy = Arrays.copyOf(password, password.length); // repository ghi đè bản này
            changed();
            accounts.createStudentAccount(studentId, username.trim(), copy, this::onCreated);
            return true;
        } finally {
            Arrays.fill(password, '\0');
            Arrays.fill(confirm, '\0');
        }
    }

    private void onCreated(Result<StudentAccount> r) {
        if (r.isOk()) {
            account = r.data;
            if (student != null) student.userId = r.data.userId; // hồ sơ hiển thị "Đã có tài khoản" ngay
            state = State.CREATED;
            changed();
            return;
        }
        lastError = r;
        if (isDefinite(r)) {
            applyRejection(r);
            changed();
            return;
        }
        recheck();
    }

    /** 4xx = Backend đã từ chối và rollback (không tạo gì). Mất mạng/5xx/phản hồi lạ = chưa xác định. */
    static boolean isDefinite(Result<?> r) { return r.httpStatus >= 400 && r.httpStatus < 500; }

    private void applyRejection(Result<?> r) {
        Map<String, String> e = new LinkedHashMap<>();
        if ("STUDENT_ALREADY_LINKED".equals(r.code)) {
            state = State.LINKED;
            fieldErrors = e;
            return;
        }
        if ("USERNAME_ALREADY_EXISTS".equals(r.code)) e.put(F_USERNAME, "Tên đăng nhập đã tồn tại");
        else if ("PASSWORD_TOO_LONG".equals(r.code)) e.put(F_PASSWORD, "Mật khẩu quá dài (tối đa 72 byte UTF-8)");
        if (r.fieldErrors != null) {
            for (Map.Entry<String, String> f : r.fieldErrors.entrySet()) {
                if (F_USERNAME.equals(f.getKey()) || F_PASSWORD.equals(f.getKey())) e.put(f.getKey(), f.getValue());
            }
        }
        fieldErrors = e;
        state = State.REJECTED;
    }

    /** Sau lỗi chưa xác định: chỉ ĐỌC hồ sơ (không gửi lại POST). Người dùng cũng gọi khi ở UNCERTAIN. */
    public boolean recheck() {
        if (state == State.CHECKING) return false;
        state = State.CHECKING;
        changed();
        students.get(String.valueOf(studentId), g -> {
            if (!g.isOk()) {
                state = State.UNCERTAIN;
                changed();
                return;
            }
            student = g.data;
            if (g.data.userId != null) {
                linkedAfterUncertain = true;
                state = State.LINKED;
            } else {
                state = State.REJECTED; // hồ sơ chưa liên kết → Backend chưa tạo (transaction) → được thử lại
            }
            changed();
        });
        return true;
    }

    private void changed() { if (listener != null) listener.onChanged(); }
}
