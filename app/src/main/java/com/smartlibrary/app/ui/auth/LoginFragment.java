package com.smartlibrary.app.ui.auth;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavOptions;

import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentLoginBinding;
import com.smartlibrary.app.demo.DemoCredentials;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.Role;
import com.smartlibrary.app.model.UserAccount;
import com.smartlibrary.app.repository.RepositoryProvider;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.AuthViewModel;

/**
 * Đăng nhập.
 * <ul>
 *   <li>Remote (ApiConfig.REMOTE_AUTH): username/password → GET /api/v1/auth/me (HTTP Basic);
 *       vai trò do Backend trả quyết định điều hướng. Không có lựa chọn vai trò, không điền sẵn mật khẩu.</li>
 *   <li>Chế độ Demo: chọn vai trò + tài khoản mẫu như trước.</li>
 * </ul>
 */
public class LoginFragment extends BaseFragment {
    private FragmentLoginBinding b;
    private AuthViewModel vm;
    private Role role = Role.USER;
    private final boolean remote = RepositoryProvider.isRemoteAuth();

    @Override protected boolean topLevel() { return true; }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentLoginBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        vm = new ViewModelProvider(this).get(AuthViewModel.class);
        if (remote) {
            // Vai trò do Backend quyết định → bỏ lựa chọn vai trò để tránh hiểu nhầm.
            b.roleToggle.setVisibility(View.GONE);
            b.loginIdBox.setHint("Tên đăng nhập");
            b.loginId.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            b.loginButton.setBackgroundTintList(requireContext().getColorStateList(R.color.btn_student));
        } else {
            b.roleStudent.setOnClickListener(v -> pick(Role.USER));
            b.roleAdmin.setOnClickListener(v -> pick(Role.ADMIN));
            pick(Role.USER);
            b.loginPassword.setText(DemoCredentials.DEMO_PASSWORD);
        }
        // E2E-02: chú thích Demo (PIN/PUK mẫu) chỉ ở Chế độ Demo; Remote luôn ẩn.
        b.loginDemoNote.setVisibility(remote ? View.GONE : View.VISIBLE);
        b.loginButton.setOnClickListener(v -> submit());
        vm.busy().observe(getViewLifecycleOwner(), busy -> {
            b.loginButton.setEnabled(!busy);
            b.loginButton.setText(busy ? "Đang đăng nhập…" : getString(R.string.login));
        });
        vm.login().observe(getViewLifecycleOwner(), e -> {
            Result<UserAccount> r = e.take();
            if (r == null) return;
            if (r.isOk()) enter(r.data);
            else {
                // Không xóa username; xóa mật khẩu khi sai thông tin/tài khoản bị khóa.
                if (r.httpStatus == 401) b.loginPassword.setText(null);
                b.loginPasswordBox.setError(r.message);
                Ui.shake(b.loginForm);
            }
        });
        // Hiệu ứng vào màn hình (slIn lần lượt)
        Ui.stagger(b.loginContent, 0);
    }

    private void pick(Role r) {
        role = r;
        b.roleStudent.setSelected(r == Role.USER);
        b.roleAdmin.setSelected(r == Role.ADMIN);
        b.roleStudent.setTextColor(Ui.color(requireContext(), r == Role.USER ? R.color.sl_green_dark : R.color.sl_text_muted));
        b.roleAdmin.setTextColor(Ui.color(requireContext(), r == Role.ADMIN ? R.color.sl_admin : R.color.sl_text_muted));
        b.loginIdBox.setHint(r == Role.USER ? "MSSV" : "Mã thủ thư");
        b.loginId.setText(r == Role.USER ? DemoCredentials.STUDENT_LOGIN : DemoCredentials.ADMIN_LOGIN);
        b.loginButton.setBackgroundTintList(requireContext().getColorStateList(r == Role.USER ? R.color.btn_student : R.color.btn_admin));
        b.loginPasswordBox.setError(null);
    }

    private void submit() {
        String id = b.loginId.getText() == null ? "" : b.loginId.getText().toString();
        String pw = b.loginPassword.getText() == null ? "" : b.loginPassword.getText().toString();
        if (id.trim().isEmpty()) { b.loginIdBox.setError(remote ? "Nhập tên đăng nhập" : "Nhập mã đăng nhập"); return; }
        b.loginIdBox.setError(null);
        if (remote && pw.isEmpty()) { b.loginPasswordBox.setError("Nhập mật khẩu"); return; }
        b.loginPasswordBox.setError(null);
        vm.login(id, pw, role);
    }

    /** Login transition: form trượt xuống mờ dần rồi chuyển sang Dashboard. */
    private void enter(UserAccount u) {
        b.loginForm.animate().alpha(0f).translationY(Ui.dp(requireContext(), 24)).setDuration(220).withEndAction(() -> {
            if (!isAdded()) return;
            int dest = u.role == Role.ADMIN ? R.id.adminHome : R.id.studentHome;
            nav().navigate(dest, null, new NavOptions.Builder().setPopUpTo(R.id.login, true).build());
        }).start();
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; }
}
