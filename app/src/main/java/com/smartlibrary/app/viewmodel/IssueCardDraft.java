package com.smartlibrary.app.viewmodel;

import androidx.annotation.Nullable;

import com.smartlibrary.app.model.CardSession;
import com.smartlibrary.app.model.ChipStatus;
import com.smartlibrary.app.model.Reader;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Bản nháp phát hành thẻ phía Android (Master Spec §9.3, Phụ lục A §3.1–3.2). Thuần Java, không
 * gọi mạng; chỉ kiểm tra điều kiện trước khi gửi:
 * <ul>
 *   <li>Có sinh viên; phiên Card Session CONNECTED với thẻ đang {@code BLANK} (đọc bằng GET_STATUS).</li>
 *   <li>PIN 4–6 chữ số, nhập lại khớp (giữ dạng {@code char[]}, xoá sau khi gửi/huỷ).</li>
 *   <li>Độ dài theo byte của Profile 100B: MSSV ≤ 12 byte ASCII (chặn); họ tên ≤ 48 byte UTF-8 và
 *   lớp/khoa ≤ 32 byte UTF-8 (cảnh báo — Spec: Backend cắt theo byte).</li>
 * </ul>
 * PUK không nằm trong bản nháp: nguồn PUK chưa chốt (Spec §9.3 "Admin nhập" ↔ yêu cầu M2A "hiển
 * thị PUK một lần"), chờ hợp đồng M2.
 */
public final class IssueCardDraft {
    public static final int STUDENT_CODE_BYTES = 12;
    public static final int FULL_NAME_BYTES = 48;
    public static final int CLASS_DEPARTMENT_BYTES = 32;

    public enum Problem {
        NO_STUDENT, STUDENT_CODE_INVALID, NO_SESSION, CARD_NOT_BLANK, PIN_MISSING, PIN_INVALID, PIN_MISMATCH
    }

    /** Dữ liệu gửi đi (sau validate). PIN là bản sao; bên gửi phải {@link #wipe()} sau khi dùng. */
    public static final class Command {
        public final String studentId;
        public final String sessionId;
        public final String expiresOn;
        private char[] pin;

        Command(String studentId, String sessionId, String expiresOn, char[] pin) {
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

    @Nullable private Reader student;
    @Nullable private CardSession session;
    @Nullable private char[] pin;
    @Nullable private char[] pinConfirm;
    private String expiresOn;

    public void setStudent(@Nullable Reader s) { student = s; }

    @Nullable public Reader student() { return student; }

    /** Cập nhật từ CardSessionLifecycle mỗi lần trạng thái phiên thay đổi. */
    public void setSession(@Nullable CardSession s) { session = s; }

    @Nullable public CardSession session() { return session; }

    public void setExpiresOn(String isoDate) { expiresOn = isoDate; }

    public String expiresOn() { return expiresOn; }

    public void setPin(@Nullable char[] value) { wipe(pin); pin = value == null ? null : value.clone(); }

    public void setPinConfirm(@Nullable char[] value) { wipe(pinConfirm); pinConfirm = value == null ? null : value.clone(); }

    public boolean hasPin() { return pin != null; }

    /** Xoá PIN khỏi bộ nhớ (huỷ wizard, rời màn hình, sau khi gửi). */
    public void clearPin() { wipe(pin); wipe(pinConfirm); pin = null; pinConfirm = null; }

    private static void wipe(@Nullable char[] a) { if (a != null) Arrays.fill(a, '\0'); }

    // ---------- Validate ----------

    public static boolean isValidPin(@Nullable char[] p) {
        if (p == null || p.length < 4 || p.length > 6) return false;
        for (char c : p) if (c < '0' || c > '9') return false;
        return true;
    }

    public static int utf8Bytes(@Nullable String s) { return s == null ? 0 : s.getBytes(StandardCharsets.UTF_8).length; }

    static boolean isAsciiCode(@Nullable String s) {
        if (s == null || s.isEmpty() || s.length() > STUDENT_CODE_BYTES) return false;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) > 0x7E || s.charAt(i) < 0x20) return false;
        return true;
    }

    /** Lỗi chặn phát hành (rỗng = có thể xác nhận). Thứ tự theo các bước wizard. */
    public List<Problem> problems() {
        List<Problem> out = new ArrayList<>();
        if (student == null) out.add(Problem.NO_STUDENT);
        else if (!isAsciiCode(student.studentCode)) out.add(Problem.STUDENT_CODE_INVALID);
        if (session == null || session.status == null) out.add(Problem.NO_SESSION);
        else if (!ChipStatus.BLANK.equals(session.status.appletState)) out.add(Problem.CARD_NOT_BLANK);
        if (pin == null) out.add(Problem.PIN_MISSING);
        else if (!isValidPin(pin)) out.add(Problem.PIN_INVALID);
        else if (pinConfirm == null || !Arrays.equals(pin, pinConfirm)) out.add(Problem.PIN_MISMATCH);
        return Collections.unmodifiableList(out);
    }

    /** Cảnh báo không chặn: dữ liệu sẽ bị cắt/thiếu khi ghi Profile 100B. */
    public List<String> warnings() {
        List<String> out = new ArrayList<>();
        if (student == null) return out;
        if (utf8Bytes(student.fullName) > FULL_NAME_BYTES)
            out.add("Họ tên dài " + utf8Bytes(student.fullName) + " byte UTF-8 > " + FULL_NAME_BYTES + " byte trên thẻ — sẽ bị cắt.");
        if (utf8Bytes(student.classDepartment) > CLASS_DEPARTMENT_BYTES)
            out.add("Lớp/Khoa dài " + utf8Bytes(student.classDepartment) + " byte UTF-8 > " + CLASS_DEPARTMENT_BYTES + " byte trên thẻ — sẽ bị cắt.");
        if (student.dateOfBirth == null || student.dateOfBirth.isEmpty())
            out.add("Hồ sơ chưa có ngày sinh — trường ngày sinh trên thẻ sẽ để trống/giá trị mặc định theo Backend.");
        return out;
    }

    public static String message(Problem p) {
        switch (p) {
            case NO_STUDENT: return "Chưa chọn sinh viên.";
            case STUDENT_CODE_INVALID: return "MSSV phải là ASCII, tối đa " + STUDENT_CODE_BYTES + " ký tự để ghi lên thẻ.";
            case NO_SESSION: return "Chưa có phiên đầu đọc. Mở Đầu đọc và cắm thẻ trắng.";
            case CARD_NOT_BLANK: return "Thẻ trong đầu đọc không phải thẻ trắng (BLANK). Một thẻ chỉ được phát hành một lần.";
            case PIN_MISSING: return "Chưa thiết lập PIN ban đầu.";
            case PIN_INVALID: return "PIN gồm 4–6 chữ số.";
            case PIN_MISMATCH: default: return "PIN nhập lại không khớp.";
        }
    }

    /** Tạo lệnh gửi nếu hợp lệ; null nếu còn lỗi. PIN được sao chép vào lệnh. */
    @Nullable
    public Command build() {
        if (!problems().isEmpty()) return null;
        return new Command(student.id, session.sessionId, expiresOn, pin.clone());
    }

    @Override public String toString() { return "IssueCardDraft[pin=REDACTED]"; }
}
