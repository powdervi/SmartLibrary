package com.smartlibrary.app.viewmodel;

import androidx.annotation.Nullable;

import com.smartlibrary.app.model.CardSession;
import com.smartlibrary.app.model.ChipStatus;
import com.smartlibrary.app.model.Reader;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.GregorianCalendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Bản nháp phát hành thẻ (Master Spec v1.1 §9.3; REST M2 v1.0 APPROVED §1.1, §5, §6). Thuần Java, không gọi mạng.
 * Kiểm tra TRƯỚC khi gửi, cùng quy tắc với Backend {@code IssueProfiles} — KHÔNG tự cắt dữ liệu (M2-D5):
 * <ul>
 *   <li>MSSV: ASCII in được {@code 0x21–0x7E}, 1–12 ký tự.</li>
 *   <li>Họ tên: bắt buộc, Unicode NFC, ≤ 48 byte UTF-8, không có U+0000.</li>
 *   <li>Lớp/Khoa: tuỳ chọn, NFC, ≤ 32 byte UTF-8, không có U+0000.</li>
 *   <li>Ngày sinh: bắt buộc, {@code yyyy-MM-dd} hợp lệ, từ 1900-01-01 tới hôm nay (M2-D4).</li>
 *   <li>{@code expiresOn}: sau hôm nay và ≤ hôm nay + 10 năm, "hôm nay" theo Asia/Ho_Chi_Minh (M2-D7).</li>
 *   <li>Phiên Card Session CONNECTED, thẻ BLANK; PIN 4–6 chữ số, nhập lại khớp ({@code char[]}, xoá sau khi dùng).</li>
 * </ul>
 * Backend vẫn là nơi quyết định cuối (lỗi 400/422 hiển thị theo {@code fieldErrors}).
 */
public final class IssueCardDraft {
    public static final int STUDENT_CODE_BYTES = 12;
    public static final int FULL_NAME_BYTES = 48;
    public static final int CLASS_DEPARTMENT_BYTES = 32;
    public static final int MAX_VALIDITY_YEARS = 10;
    public static final TimeZone ZONE = TimeZone.getTimeZone("Asia/Ho_Chi_Minh");

    public enum Problem {
        NO_STUDENT, STUDENT_CODE_INVALID, FULL_NAME_INVALID, FULL_NAME_TOO_LONG, CLASS_DEPARTMENT_INVALID,
        CLASS_DEPARTMENT_TOO_LONG, DOB_MISSING, DOB_INVALID, EXPIRY_INVALID,
        NO_SESSION, CARD_NOT_BLANK, PIN_MISSING, PIN_INVALID, PIN_MISMATCH
    }

    /** Đồng hồ (mili giây epoch) — thay được trong test. */
    public interface Clock { long now(); }

    /** Dữ liệu gửi đi (sau validate). PIN là bản sao; bên nhận phải {@link #wipe()} khi xong. */
    public static final class Command {
        public final long studentId;
        public final String sessionId;
        public final String expiresOn;
        private char[] pin;

        Command(long studentId, String sessionId, String expiresOn, char[] pin) {
            this.studentId = studentId;
            this.sessionId = sessionId;
            this.expiresOn = expiresOn;
            this.pin = pin;
        }

        @Nullable public char[] pin() { return pin; }

        public void wipe() {
            if (pin != null) Arrays.fill(pin, '\0');
            pin = null;
        }

        @Override public String toString() { return "IssueCard.Command[student=" + studentId + ", pin=REDACTED]"; }
    }

    private final Clock clock;
    @Nullable private Reader student;
    @Nullable private CardSession session;
    @Nullable private char[] pin;
    @Nullable private char[] pinConfirm;
    @Nullable private String expiresOn;

    public IssueCardDraft() { this(System::currentTimeMillis); }

    public IssueCardDraft(Clock clock) { this.clock = clock; }

    public void setStudent(@Nullable Reader s) { student = s; }

    @Nullable public Reader student() { return student; }

    /** Cập nhật từ CardSessionLifecycle mỗi lần trạng thái phiên thay đổi. */
    public void setSession(@Nullable CardSession s) { session = s; }

    @Nullable public CardSession session() { return session; }

    public void setExpiresOn(@Nullable String isoDate) { expiresOn = isoDate; }

    /** Hạn thẻ = hôm nay (Asia/Ho_Chi_Minh) + {@code years} năm. */
    public void setValidityYears(int years) { expiresOn = plusYears(today(), years); }

    @Nullable public String expiresOn() { return expiresOn; }

    public void setPin(@Nullable char[] value) { wipe(pin); pin = value == null ? null : value.clone(); }

    public void setPinConfirm(@Nullable char[] value) { wipe(pinConfirm); pinConfirm = value == null ? null : value.clone(); }

    public boolean hasPin() { return pin != null; }

    /** Xoá PIN khỏi bộ nhớ (huỷ wizard, rời màn hình, sau khi chuyển sang giao dịch). */
    public void clearPin() { wipe(pin); wipe(pinConfirm); pin = null; pinConfirm = null; }

    private static void wipe(@Nullable char[] a) { if (a != null) Arrays.fill(a, '\0'); }

    // ---------- Ngày theo Asia/Ho_Chi_Minh (minSdk 24: không dùng java.time) ----------

    /** Hôm nay {@code yyyy-MM-dd} theo Asia/Ho_Chi_Minh. */
    public String today() {
        Calendar c = new GregorianCalendar(ZONE, Locale.US);
        c.setTimeInMillis(clock.now());
        return iso(c);
    }

    static String iso(Calendar c) {
        return String.format(Locale.US, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    /** Ngày ISO hợp lệ (không lenient: 2023-02-29 sai). null nếu sai định dạng. */
    @Nullable
    static Calendar parse(@Nullable String s) {
        if (s == null || !s.matches("\\d{4}-\\d{2}-\\d{2}")) return null;
        Calendar c = new GregorianCalendar(ZONE, Locale.US);
        c.clear();
        c.setLenient(false);
        try {
            c.set(Integer.parseInt(s.substring(0, 4)), Integer.parseInt(s.substring(5, 7)) - 1, Integer.parseInt(s.substring(8, 10)));
            c.getTimeInMillis();
            return c;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** {@code date + years} (29/02 → 28/02 như Java LocalDate.plusYears). */
    static String plusYears(String date, int years) {
        Calendar c = parse(date);
        if (c == null) throw new IllegalArgumentException("date");
        c.setLenient(true);
        c.add(Calendar.YEAR, years);
        return iso(c);
    }

    /** Ngày sinh hợp lệ: 1900-01-01 ≤ dob ≤ hôm nay (ICT). Chuỗi ISO so sánh được theo thứ tự từ điển. */
    public boolean isValidDob(@Nullable String dob) {
        return parse(dob) != null && dob.compareTo("1900-01-01") >= 0 && dob.compareTo(today()) <= 0;
    }

    /** {@code today < expiresOn ≤ today + 10 năm} (ICT). */
    public boolean isValidExpiry(@Nullable String exp) {
        if (parse(exp) == null) return false;
        String t = today();
        return exp.compareTo(t) > 0 && exp.compareTo(plusYears(t, MAX_VALIDITY_YEARS)) <= 0;
    }

    // ---------- Validate ----------

    public static boolean isValidPin(@Nullable char[] p) {
        if (p == null || p.length < 4 || p.length > 6) return false;
        for (char c : p) if (c < '0' || c > '9') return false;
        return true;
    }

    /** Số byte UTF-8 sau chuẩn hoá NFC (cách Backend đo). */
    public static int utf8Bytes(@Nullable String s) {
        return s == null ? 0 : Normalizer.normalize(s, Normalizer.Form.NFC).getBytes(StandardCharsets.UTF_8).length;
    }

    static boolean isAsciiCode(@Nullable String s) {
        if (s == null || s.isEmpty() || s.length() > STUDENT_CODE_BYTES) return false;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) < 0x21 || s.charAt(i) > 0x7E) return false;
        return true;
    }

    private static boolean blank(@Nullable String s) { return s == null || s.trim().isEmpty(); }

    /** Lỗi chặn phát hành (rỗng = có thể xác nhận). Thứ tự theo các bước wizard. */
    public List<Problem> problems() {
        List<Problem> out = new ArrayList<>(profileProblems());
        if (!isValidExpiry(expiresOn)) out.add(Problem.EXPIRY_INVALID);
        if (session == null || session.status == null) out.add(Problem.NO_SESSION);
        else if (!ChipStatus.BLANK.equals(session.status.appletState)) out.add(Problem.CARD_NOT_BLANK);
        if (pin == null) out.add(Problem.PIN_MISSING);
        else if (!isValidPin(pin)) out.add(Problem.PIN_INVALID);
        else if (pinConfirm == null || !Arrays.equals(pin, pinConfirm)) out.add(Problem.PIN_MISMATCH);
        return Collections.unmodifiableList(out);
    }

    /** Lỗi hồ sơ sinh viên (bước 1) — phải sửa hồ sơ trong MySQL, không cắt. */
    public List<Problem> profileProblems() {
        List<Problem> out = new ArrayList<>();
        if (student == null) { out.add(Problem.NO_STUDENT); return out; }
        if (!isAsciiCode(student.studentCode)) out.add(Problem.STUDENT_CODE_INVALID);
        if (blank(student.fullName) || student.fullName.indexOf('\0') >= 0) out.add(Problem.FULL_NAME_INVALID);
        else if (utf8Bytes(student.fullName) > FULL_NAME_BYTES) out.add(Problem.FULL_NAME_TOO_LONG);
        if (student.classDepartment != null && student.classDepartment.indexOf('\0') >= 0) out.add(Problem.CLASS_DEPARTMENT_INVALID);
        else if (utf8Bytes(student.classDepartment) > CLASS_DEPARTMENT_BYTES) out.add(Problem.CLASS_DEPARTMENT_TOO_LONG);
        if (blank(student.dateOfBirth)) out.add(Problem.DOB_MISSING);
        else if (!isValidDob(student.dateOfBirth)) out.add(Problem.DOB_INVALID);
        return out;
    }

    public static String message(Problem p) {
        switch (p) {
            case NO_STUDENT: return "Chưa chọn sinh viên.";
            case STUDENT_CODE_INVALID: return "MSSV phải là ASCII in được (không dấu, không khoảng trắng), 1–" + STUDENT_CODE_BYTES + " ký tự.";
            case FULL_NAME_INVALID: return "Họ tên trống hoặc chứa ký tự không hợp lệ.";
            case FULL_NAME_TOO_LONG: return "Họ tên vượt " + FULL_NAME_BYTES + " byte UTF-8 (NFC) trên thẻ. Sửa hồ sơ — hệ thống không tự cắt.";
            case CLASS_DEPARTMENT_INVALID: return "Lớp/Khoa chứa ký tự không hợp lệ.";
            case CLASS_DEPARTMENT_TOO_LONG: return "Lớp/Khoa vượt " + CLASS_DEPARTMENT_BYTES + " byte UTF-8 (NFC) trên thẻ. Sửa hồ sơ — hệ thống không tự cắt.";
            case DOB_MISSING: return "Hồ sơ chưa có ngày sinh. Ngày sinh bắt buộc để phát hành thẻ.";
            case DOB_INVALID: return "Ngày sinh không hợp lệ (phải từ 01/01/1900 tới hôm nay).";
            case EXPIRY_INVALID: return "Hạn thẻ phải sau hôm nay và không quá " + MAX_VALIDITY_YEARS + " năm (giờ Việt Nam).";
            case NO_SESSION: return "Chưa có phiên đầu đọc. Mở Đầu đọc và cắm thẻ trắng.";
            case CARD_NOT_BLANK: return "Thẻ trong đầu đọc không phải thẻ trắng (BLANK). Một thẻ chỉ được phát hành một lần.";
            case PIN_MISSING: return "Sinh viên chưa thiết lập PIN.";
            case PIN_INVALID: return "PIN gồm 4–6 chữ số.";
            case PIN_MISMATCH: default: return "PIN nhập lại không khớp.";
        }
    }

    /** Tạo lệnh gửi nếu hợp lệ; null nếu còn lỗi hoặc studentId không phải số. PIN được sao chép vào lệnh. */
    @Nullable
    public Command build() {
        if (!problems().isEmpty()) return null;
        long id;
        try {
            id = Long.parseLong(student.id);
        } catch (NumberFormatException e) {
            return null;
        }
        if (id <= 0) return null;
        return new Command(id, session.sessionId, expiresOn, pin.clone());
    }

    @Override public String toString() { return "IssueCardDraft[pin=REDACTED]"; }
}
