package com.smartlibrary.app.ui.admin.reader;

import android.os.Bundle;
import android.text.InputType;
import android.util.Patterns;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputLayout;
import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentScrollBinding;
import com.smartlibrary.app.model.Reader;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.repository.RepositoryProvider;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.Forms;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.PatronViewModel;

import java.util.Map;

/**
 * Thêm / sửa bạn đọc.
 * Remote: POST /api/v1/students (tạo) và PATCH /api/v1/students/{id} (chỉ gửi trường đã đổi;
 * MSSV không sửa được). Lỗi fieldErrors của Backend hiển thị tại từng trường.
 * Demo: biểu mẫu mẫu cũ (email, điện thoại, khoa…).
 */
public class PatronFormFragment extends BaseFragment {
    private static final String[] FACULTIES = {"Công nghệ thông tin", "Điện tử viễn thông", "Kinh tế", "Cơ khí", "Ngoại ngữ", "Toán tin"};
    private FragmentScrollBinding b;
    private PatronViewModel vm;
    private final boolean remote = RepositoryProvider.isRemoteStudents();
    // Remote
    private TextInputLayout fDob, fClass, fAvatar;
    // Demo
    private TextInputLayout fEmail, fPhone, fCohort;
    private ChipGroup fac;
    private TextView facErr;
    // Chung
    private TextInputLayout fName, fCode;
    private boolean built;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentScrollBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        String id = arg("id");
        TopBar.setup(b.bar, true, id == null ? "Thêm bạn đọc" : "Sửa bạn đọc", R.drawable.ic_close, v -> back());
        vm = new ViewModelProvider(this).get(PatronViewModel.class);
        vm.saved().observe(getViewLifecycleOwner(), e -> {
            Result<Reader> r = e.take();
            if (r == null) return;
            if (r.isOk()) { toast("Đã lưu hồ sơ " + r.data.fullName); back(); }
            else { showFieldErrors(r); error(r.message); Ui.shake(b.scrollContent); }
        });
        vm.busy().observe(getViewLifecycleOwner(), busy -> b.scrollPrimary.setEnabled(!busy));
        if (id == null) build(null);
        else {
            vm.reader.observe(getViewLifecycleOwner(), r -> {
                if (r == null || built) return;
                if (r.isOk()) build(r.data);
                else { built = true; Steps.note(b.scrollContent, r.message, Steps.Tone.RED); }
            });
            vm.get(id);
        }
    }

    private void build(Reader r) {
        built = true;
        LinearLayout p = b.scrollContent;
        if (remote) buildRemote(p, r); else buildDemo(p, r);
        Ui.show(b.scrollFooter, true);
        b.scrollPrimary.setText(r == null ? "Thêm bạn đọc" : "Lưu thay đổi");
        b.scrollPrimary.setOnClickListener(v -> { if (remote) saveRemote(r); else saveDemo(r); });
        Ui.stagger(p, 0);
    }

    // ============================== Remote (Backend thật) ==============================

    private void buildRemote(LinearLayout p, Reader r) {
        fName = Forms.field(p, "Họ và tên", r == null ? "" : r.fullName, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        fCode = Forms.field(p, "MSSV (4–12 chữ cái hoặc chữ số)", r == null ? "" : r.studentCode,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        if (r != null) { fCode.setEnabled(false); fCode.setHelperText("MSSV không thể thay đổi"); }
        fDob = Forms.field(p, "Ngày sinh (dd/MM/yyyy, tuỳ chọn)", r == null || r.dateOfBirth == null ? "" : Fmt.isoDate(r.dateOfBirth),
                InputType.TYPE_CLASS_DATETIME | InputType.TYPE_DATETIME_VARIATION_DATE);
        fClass = Forms.field(p, "Lớp / Khoa (tuỳ chọn)", r == null ? "" : nz(r.classDepartment), InputType.TYPE_CLASS_TEXT);
        fAvatar = Forms.field(p, "Ảnh đại diện — URL (tuỳ chọn)", r == null ? "" : nz(r.avatarUrl), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
    }

    private static String nz(String s) { return s == null ? "" : s; }

    private void saveRemote(Reader old) {
        boolean ok = true;
        String name = Forms.text(fName), code = Forms.text(fCode).toUpperCase(java.util.Locale.ROOT);
        String dobText = Forms.text(fDob), cls = Forms.text(fClass), avatar = Forms.text(fAvatar);
        clearErrors();
        if (name.isEmpty()) { fName.setError("Nhập họ tên"); ok = false; }
        else if (name.length() > 150) { fName.setError("Tối đa 150 ký tự"); ok = false; }
        if (old == null && !code.matches("[A-Za-z0-9]{4,12}")) { fCode.setError("Gồm 4–12 chữ cái hoặc chữ số"); ok = false; }
        String dob = null;
        if (!dobText.isEmpty()) {
            dob = Fmt.vnDateToIso(dobText);
            if (dob == null) { fDob.setError("Ngày không hợp lệ (dd/MM/yyyy)"); ok = false; }
            else if (dob.compareTo(new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date())) >= 0) {
                fDob.setError("Phải là ngày trong quá khứ"); ok = false;
            }
        }
        if (cls.length() > 120) { fClass.setError("Tối đa 120 ký tự"); ok = false; }
        if (!avatar.isEmpty() && (avatar.length() > 512 || !avatar.matches("(?i)https?://.+") || !Patterns.WEB_URL.matcher(avatar).matches())) {
            fAvatar.setError("URL không hợp lệ (http/https, tối đa 512 ký tự)"); ok = false;
        }
        if (old != null) {
            // PATCH: trường rỗng = "giữ nguyên" theo hợp đồng Backend → không thể xóa giá trị đã có.
            if (dobText.isEmpty() && old.dateOfBirth != null) { fDob.setError("Backend chưa hỗ trợ xóa ngày sinh"); ok = false; }
            if (cls.isEmpty() && old.classDepartment != null) { fClass.setError("Backend chưa hỗ trợ xóa lớp/khoa"); ok = false; }
            if (avatar.isEmpty() && old.avatarUrl != null) { fAvatar.setError("Backend chưa hỗ trợ xóa ảnh"); ok = false; }
        }
        if (!ok) { Ui.shake(b.scrollContent); return; }
        if (old == null) {
            Reader r = new Reader();
            r.studentCode = code; r.fullName = name; r.dateOfBirth = dob;
            r.classDepartment = cls.isEmpty() ? null : cls;
            r.avatarUrl = avatar.isEmpty() ? null : avatar;
            vm.create(r);
            return;
        }
        Reader changes = new Reader();
        if (!name.equals(old.fullName)) changes.fullName = name;
        if (dob != null && !dob.equals(old.dateOfBirth)) changes.dateOfBirth = dob;
        if (!cls.isEmpty() && !cls.equals(old.classDepartment)) changes.classDepartment = cls;
        if (!avatar.isEmpty() && !avatar.equals(old.avatarUrl)) changes.avatarUrl = avatar;
        if (changes.fullName == null && changes.dateOfBirth == null && changes.classDepartment == null && changes.avatarUrl == null) {
            toast("Không có thay đổi");
            back();
            return;
        }
        vm.update(old.id, changes);
    }

    private void clearErrors() {
        for (TextInputLayout t : new TextInputLayout[]{fName, fCode, fDob, fClass, fAvatar, fEmail, fPhone}) {
            if (t != null) t.setError(null);
        }
    }

    /** Hiển thị error.fieldErrors của Backend tại trường tương ứng; 409 trùng MSSV → trường MSSV. */
    private void showFieldErrors(Result<Reader> r) {
        if (!remote) return;
        for (Map.Entry<String, String> e : r.fieldErrors.entrySet()) {
            TextInputLayout t = fieldFor(e.getKey());
            if (t != null) t.setError(e.getValue());
        }
        if ("STUDENT_CODE_ALREADY_EXISTS".equals(r.code) && fCode != null) fCode.setError("MSSV đã tồn tại");
    }

    private TextInputLayout fieldFor(String field) {
        switch (field) {
            case "studentCode": return fCode;
            case "fullName": return fName;
            case "dateOfBirth": return fDob;
            case "classDepartment": return fClass;
            case "avatarUrl": return fAvatar;
            default: return null;
        }
    }

    // ============================== Chế độ Demo ==============================

    private void buildDemo(LinearLayout p, Reader r) {
        fName = Forms.field(p, "Họ và tên", r == null ? "" : r.fullName, 0);
        fCode = Forms.field(p, "MSSV (8 chữ số)", r == null ? "" : r.studentCode, InputType.TYPE_CLASS_NUMBER);
        if (r != null) fCode.setEnabled(false);
        fEmail = Forms.field(p, "Email", r == null ? "" : r.email, InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS | InputType.TYPE_CLASS_TEXT);
        fPhone = Forms.field(p, "Số điện thoại", r == null ? "" : r.phone, InputType.TYPE_CLASS_PHONE);
        fCohort = Forms.field(p, "Khóa (ví dụ K68 · 2023–2028)", r == null ? "" : r.cohort, InputType.TYPE_CLASS_TEXT);
        Steps.caption(p, "Khoa");
        fac = Forms.chips(p, FACULTIES, r == null ? null : r.faculty);
        facErr = Steps.caption(p, "");
        facErr.setTextColor(Ui.color(requireContext(), R.color.sl_red));
    }

    private void saveDemo(Reader old) {
        boolean ok = true;
        if (Forms.text(fName).length() < 2) { fName.setError("Nhập họ tên"); ok = false; } else fName.setError(null);
        if (!Forms.text(fCode).matches("\\d{8}")) { fCode.setError("MSSV gồm 8 chữ số"); ok = false; } else fCode.setError(null);
        String email = Forms.text(fEmail);
        if (!email.isEmpty() && !Patterns.EMAIL_ADDRESS.matcher(email).matches()) { fEmail.setError("Email không hợp lệ"); ok = false; } else fEmail.setError(null);
        if (!Forms.text(fPhone).matches("0\\d{9}")) { fPhone.setError("Số điện thoại gồm 10 chữ số, bắt đầu bằng 0"); ok = false; } else fPhone.setError(null);
        String faculty = Forms.checked(fac);
        facErr.setText(faculty == null ? "Chọn khoa" : "");
        if (faculty == null) ok = false;
        if (!ok) { Ui.shake(b.scrollContent); return; }
        Reader r = new Reader();
        r.id = old == null ? null : old.id;
        r.fullName = Forms.text(fName); r.studentCode = Forms.text(fCode); r.email = email; r.phone = Forms.text(fPhone);
        r.cohort = Forms.text(fCohort); r.faculty = faculty;
        if (old == null) vm.create(r); else vm.update(old.id, r);
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; }
}
