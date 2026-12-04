package com.smartlibrary.app.ui.admin.reader;

import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.textfield.TextInputLayout;
import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentScrollBinding;
import com.smartlibrary.app.model.Reader;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.StudentAccount;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.Forms;
import com.smartlibrary.app.ui.components.Rows;
import com.smartlibrary.app.ui.components.SecureScreen;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.StudentAccountFlow;
import com.smartlibrary.app.viewmodel.StudentAccountFlow.State;
import com.smartlibrary.app.viewmodel.StudentAccountViewModel;

import java.util.Locale;
import java.util.Map;

/**
 * ADMIN cấp tài khoản đăng nhập STUDENT cho một hồ sơ sinh viên ({@code POST /api/v1/users}).
 * Role cố định STUDENT. Mật khẩu ban đầu: đọc từ ô nhập thành {@code char[]}, gửi một lần, xoá ô sau khi gửi;
 * không lưu trạng thái ô (setSaveEnabled=false), không autofill, FLAG_SECURE khi màn hình mở.
 */
public class StudentAccountFragment extends BaseFragment {
    private FragmentScrollBinding b;
    private StudentAccountFlow flow;
    private LinearLayout info, status, form;
    private TextInputLayout fUser, fPass, fConfirm;
    private boolean prefilled;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentScrollBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        TopBar.setup(b.bar, true, "Cấp tài khoản", R.drawable.ic_close, v -> back());
        StudentAccountViewModel vm = new ViewModelProvider(this).get(StudentAccountViewModel.class);
        flow = vm.flow(arg("id"));
        LinearLayout p = b.scrollContent;
        if (flow == null) {
            Steps.note(p, "Chức năng cấp tài khoản cần kết nối Backend (module Sinh viên + Tài khoản).", Steps.Tone.AMBER);
            return;
        }
        SecureScreen.acquire(getActivity());
        info = Steps.infoCard(p, 0);
        status = new LinearLayout(requireContext());
        status.setOrientation(LinearLayout.VERTICAL);
        p.addView(status);
        form = new LinearLayout(requireContext());
        form.setOrientation(LinearLayout.VERTICAL);
        p.addView(form);
        Steps.section(form, "Tài khoản đăng nhập");
        Rows.add(form, "Vai trò", "STUDENT (cố định)");
        fUser = Forms.field(form, "Tên đăng nhập", "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        fUser.setHelperText("3–80 ký tự: chữ, số, '.', '_', '-'. Backend lưu dạng chữ thường.");
        fPass = passwordField(form, "Mật khẩu ban đầu (tối thiểu 8 ký tự)");
        fConfirm = passwordField(form, "Nhập lại mật khẩu");
        Steps.caption(form, "Mật khẩu không được lưu trên thiết bị. Giao trực tiếp cho sinh viên.");
        Ui.show(b.scrollFooter, true);
        b.scrollPrimary.setOnClickListener(v -> onPrimary());
        b.scrollSecondary.setOnClickListener(v -> back());
        vm.ticks().observe(getViewLifecycleOwner(), t -> render());
    }

    private TextInputLayout passwordField(ViewGroup parent, String label) {
        TextInputLayout t = Forms.field(parent, label, "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        t.setEndIconMode(TextInputLayout.END_ICON_PASSWORD_TOGGLE);
        EditText e = t.getEditText();
        if (e != null) {
            e.setSaveEnabled(false); // không vào savedInstanceState
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        }
        return t;
    }

    private void onPrimary() {
        State st = flow.state();
        if (st == State.UNCERTAIN) { flow.recheck(); return; }
        if (st == State.CREATED || st == State.LINKED) { back(); return; }
        if (st == State.LOAD_FAILED) { flow.load(); return; }
        if (!flow.canSubmit()) return;
        char[] pw = chars(fPass), confirm = chars(fConfirm);
        boolean sent = flow.submit(Forms.text(fUser), pw, confirm); // flow ghi đè pw/confirm
        if (sent) { clear(fPass); clear(fConfirm); }
        else Ui.shake(b.scrollContent);
    }

    private static char[] chars(TextInputLayout t) {
        Editable e = t.getEditText() == null ? null : t.getEditText().getText();
        if (e == null) return new char[0];
        char[] out = new char[e.length()];
        e.getChars(0, e.length(), out, 0);
        return out;
    }

    private static void clear(TextInputLayout t) {
        if (t.getEditText() != null && t.getEditText().getText() != null) t.getEditText().getText().clear();
    }

    private void render() {
        if (b == null) return;
        State st = flow.state();
        Reader r = flow.student();
        info.removeAllViews();
        if (r != null) {
            Rows.mono(info, "MSSV", r.studentCode);
            Rows.add(info, "Họ và tên", r.fullName);
            Rows.add(info, "Tài khoản", r.userId == null ? "Chưa có tài khoản" : "Đã có tài khoản");
        } else {
            Rows.add(info, "Mã hồ sơ", arg("id"));
        }
        if (r != null && !prefilled && Forms.text(fUser).isEmpty() && r.studentCode != null) {
            prefilled = true;
            if (fUser.getEditText() != null) fUser.getEditText().setText(r.studentCode.toLowerCase(Locale.ROOT));
        }
        status.removeAllViews();
        boolean showForm = st == State.EDITING || st == State.REJECTED || st == State.SENDING;
        Ui.show(form, showForm);
        setEnabled(st != State.SENDING);
        showFieldErrors(flow.fieldErrors());
        b.scrollSecondary.setVisibility(View.GONE);
        b.scrollPrimary.setEnabled(st != State.SENDING && st != State.CHECKING && st != State.LOADING);
        switch (st) {
            case LOADING:
                Steps.note(status, "Đang tải hồ sơ…", Steps.Tone.BLUE);
                b.scrollPrimary.setText("Đang tải…");
                break;
            case LOAD_FAILED:
                Steps.note(status, msg(flow.lastError(), "Không tải được hồ sơ."), Steps.Tone.RED);
                b.scrollPrimary.setText("Tải lại");
                break;
            case EDITING:
                b.scrollPrimary.setText("Cấp tài khoản");
                break;
            case SENDING:
                Steps.note(status, "Đang gửi yêu cầu tạo tài khoản…", Steps.Tone.BLUE);
                b.scrollPrimary.setText("Đang gửi…");
                break;
            case REJECTED:
                Result<?> e = flow.lastError();
                String m = e == null ? null : rejectionMessage(e);
                if (m != null) Steps.note(status, m, Steps.Tone.RED);
                b.scrollPrimary.setText("Cấp tài khoản");
                break;
            case CHECKING:
                Steps.note(status, "Chưa rõ kết quả (mất kết nối hoặc lỗi máy chủ). Đang kiểm tra lại hồ sơ — KHÔNG gửi lại yêu cầu tạo.", Steps.Tone.AMBER);
                b.scrollPrimary.setText("Đang kiểm tra…");
                break;
            case UNCERTAIN:
                Steps.note(status, "Chưa xác định được tài khoản đã được tạo hay chưa (không đọc được hồ sơ). Kiểm tra lại khi có kết nối; "
                        + "không tạo lại cho đến khi biết kết quả.", Steps.Tone.AMBER);
                b.scrollPrimary.setText("Kiểm tra lại");
                break;
            case CREATED:
                StudentAccount a = flow.account();
                Steps.success(status, "Đã cấp tài khoản", "Sinh viên đăng nhập bằng tên dưới đây và mật khẩu ban đầu vừa nhập.");
                LinearLayout card = Steps.infoCard(status, 12);
                if (a != null) {
                    Rows.mono(card, "Tên đăng nhập", a.username);
                    Rows.add(card, "Vai trò", a.role);
                    Rows.add(card, "Trạng thái", a.status);
                    Rows.mono(card, "Mã tài khoản", String.valueOf(a.userId));
                }
                b.scrollPrimary.setText("Xong");
                break;
            case LINKED:
                Steps.note(status, flow.linkedAfterUncertain()
                        ? "Hồ sơ đã được liên kết tài khoản (xác nhận bằng cách đọc lại hồ sơ sau khi mất kết nối). "
                          + "Nếu không chắc tên đăng nhập/mật khẩu, liên hệ quản trị Backend."
                        : "Sinh viên này đã có tài khoản đăng nhập. Mỗi hồ sơ chỉ liên kết một tài khoản.", Steps.Tone.GREEN);
                b.scrollPrimary.setText("Quay lại");
                break;
        }
    }

    @Nullable
    private static String rejectionMessage(Result<?> e) {
        if ("USERNAME_ALREADY_EXISTS".equals(e.code)) return "Tên đăng nhập đã tồn tại. Chọn tên khác.";
        if ("VALIDATION_FAILED".equals(e.code)) return "Thông tin chưa hợp lệ — xem lỗi tại từng ô.";
        if ("STUDENT_NOT_FOUND".equals(e.code)) return "Không tìm thấy hồ sơ sinh viên.";
        return msg(e, "Không tạo được tài khoản.");
    }

    private static String msg(@Nullable Result<?> r, String fallback) {
        return r == null || r.message == null ? fallback : r.message;
    }

    private void setEnabled(boolean on) {
        for (TextInputLayout t : new TextInputLayout[]{fUser, fPass, fConfirm}) t.setEnabled(on);
    }

    private void showFieldErrors(Map<String, String> errors) {
        fUser.setError(errors.get(StudentAccountFlow.F_USERNAME));
        fPass.setError(errors.get(StudentAccountFlow.F_PASSWORD));
        fConfirm.setError(errors.get(StudentAccountFlow.F_CONFIRM));
    }

    @Override
    public void onDestroyView() {
        if (flow != null) {
            SecureScreen.release(getActivity());
            if (fPass != null) clear(fPass);
            if (fConfirm != null) clear(fConfirm);
        }
        super.onDestroyView();
        b = null;
    }
}
