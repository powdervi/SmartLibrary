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
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.Forms;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.PatronViewModel;

/** Thêm / sửa bạn đọc. */
public class PatronFormFragment extends BaseFragment {
    private static final String[] FACULTIES = {"Công nghệ thông tin", "Điện tử viễn thông", "Kinh tế", "Cơ khí", "Ngoại ngữ", "Toán tin"};
    private FragmentScrollBinding b;
    private PatronViewModel vm;
    private TextInputLayout fName, fCode, fEmail, fPhone, fCohort;
    private ChipGroup fac;
    private TextView facErr;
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
            else { error(r.message); Ui.shake(b.scrollContent); }
        });
        vm.busy().observe(getViewLifecycleOwner(), busy -> b.scrollPrimary.setEnabled(!busy));
        if (id == null) build(null);
        else {
            vm.reader.observe(getViewLifecycleOwner(), r -> { if (r != null && r.isOk() && !built) build(r.data); });
            vm.get(id);
        }
    }

    private void build(Reader r) {
        built = true;
        LinearLayout p = b.scrollContent;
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
        Ui.show(b.scrollFooter, true);
        b.scrollPrimary.setText(r == null ? "Thêm bạn đọc" : "Lưu thay đổi");
        b.scrollPrimary.setOnClickListener(v -> save(r));
        Ui.stagger(p, 0);
    }

    private void save(Reader old) {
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
        vm.save(r);
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; }
}
