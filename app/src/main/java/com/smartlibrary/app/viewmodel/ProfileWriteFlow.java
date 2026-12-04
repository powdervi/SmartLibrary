package com.smartlibrary.app.viewmodel;

import androidx.annotation.Nullable;

import com.smartlibrary.app.model.CardWriteResult;
import com.smartlibrary.app.model.ProtectedProfile;
import com.smartlibrary.app.network.dto.OneShotBody;
import com.smartlibrary.app.repository.CardDataRepository;
import com.smartlibrary.app.repository.RepoCallback;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Sửa hồ sơ TRÊN CHIP — {@code PATCH /card-sessions/{id}/profile} (APDU 31 SET_INFO 84B: họ tên 48 B + ngày sinh BCD 4 B
 * + lớp/khoa 32 B). MSSV, CardID, hạn thẻ KHÔNG đổi qua lệnh này. Cần phiên đã VERIFY_PIN. Giới hạn đo bằng byte UTF-8
 * sau NFC; quá giới hạn → báo lỗi, KHÔNG tự cắt (M2-D5). Đồng bộ/đối soát MySQL do Backend đảm nhiệm.
 */
public final class ProfileWriteFlow extends CardWriteFlow {
    public static final String F_NAME = "fullName";
    /** Tên field của Contract M3 §3 (request + fieldErrors). */
    public static final String F_DOB = "dateOfBirth";
    public static final String F_CLASS = "classDepartment";
    public static final int NAME_BYTES = IssueCardDraft.FULL_NAME_BYTES;
    public static final int CLASS_BYTES = IssueCardDraft.CLASS_DEPARTMENT_BYTES;

    @Nullable private final CardDataRepository repo;
    /** Hồ sơ đọc từ chip (GET_INFO) lúc mở màn hình — để điền sẵn và chặn ghi khi không có thay đổi. */
    @Nullable private final ProtectedProfile current;
    @Nullable private String[] pending;

    public ProfileWriteFlow(CardSessionLifecycle life, @Nullable CardDataRepository repo, @Nullable PinSession pins,
                            @Nullable ProtectedProfile current) {
        super(life, repo != null, "smartlib.remoteCardProfile", Requirement.ACTIVE_PIN_SESSION, pins, "hồ sơ");
        this.repo = repo;
        this.current = current;
    }

    @Nullable public ProtectedProfile current() { return current; }

    public static Map<String, String> validate(@Nullable String name, @Nullable String dob, @Nullable String cls) {
        Map<String, String> e = new LinkedHashMap<>();
        String n = name == null ? "" : name.trim();
        if (n.isEmpty()) e.put(F_NAME, "Họ tên không được trống");
        else if (hasControl(n)) e.put(F_NAME, "Họ tên chứa ký tự không hợp lệ");
        else if (IssueCardDraft.utf8Bytes(n) > NAME_BYTES) {
            e.put(F_NAME, "Họ tên " + IssueCardDraft.utf8Bytes(n) + " byte UTF-8, chip chỉ chứa " + NAME_BYTES + " byte — rút gọn, hệ thống không tự cắt");
        }
        if (!isValidDob(dob)) e.put(F_DOB, "Ngày sinh dạng yyyy-MM-dd, hợp lệ, không ở tương lai");
        String c = cls == null ? "" : cls.trim();
        if (hasControl(c)) e.put(F_CLASS, "Lớp/Khoa chứa ký tự không hợp lệ");
        else if (IssueCardDraft.utf8Bytes(c) > CLASS_BYTES) {
            e.put(F_CLASS, "Lớp/Khoa " + IssueCardDraft.utf8Bytes(c) + " byte UTF-8, chip chỉ chứa " + CLASS_BYTES + " byte — rút gọn");
        }
        return e;
    }

    private static boolean hasControl(String s) {
        for (int i = 0; i < s.length(); i++) if (Character.isISOControl(s.charAt(i))) return true;
        return false;
    }

    static boolean isValidDob(@Nullable String s) {
        if (s == null || !s.matches("\\d{4}-\\d{2}-\\d{2}")) return false;
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
        f.setLenient(false);
        f.setTimeZone(IssueCardDraft.ZONE);
        try {
            Date d = f.parse(s);
            int year = Integer.parseInt(s.substring(0, 4));
            return d != null && year >= 1900 && d.getTime() <= System.currentTimeMillis();
        } catch (ParseException | NumberFormatException e) {
            return false;
        }
    }

    /** @return true nếu đã bắt đầu kiểm phiên. */
    public boolean submit(@Nullable String name, @Nullable String dob, @Nullable String cls) {
        if (!canSubmit() || repo == null) return false;
        Map<String, String> errors = validate(name, dob, cls);
        String n = OneShotBody.nfc(name == null ? "" : name.trim());
        String c = OneShotBody.nfc(cls == null ? "" : cls.trim());
        if (errors.isEmpty() && current != null && n.equals(OneShotBody.nfc(nz(current.fullName)))
                && Objects.equals(dob, current.birthDate) && c.equals(OneShotBody.nfc(nz(current.classDepartment)))) {
            errors.put(F_NAME, "Không có thay đổi so với hồ sơ trên chip");
        }
        if (!errors.isEmpty()) {
            rejectFields(errors);
            return false;
        }
        pending = new String[]{n, dob, c};
        return start();
    }

    private static String nz(@Nullable String s) { return s == null ? "" : s; }

    @Override
    protected void wipePending() { pending = null; }

    @Override
    protected void send(String sessionId, RepoCallback<CardWriteResult> cb) {
        String[] p = pending;
        pending = null;
        if (repo == null || p == null) return;
        repo.updateProfile(sessionId, p[0], p[1], p[2], cb);
    }
}
