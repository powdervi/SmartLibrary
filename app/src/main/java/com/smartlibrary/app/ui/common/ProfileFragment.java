package com.smartlibrary.app.ui.common;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentScrollBinding;
import com.smartlibrary.app.databinding.ViewHeroBinding;
import com.smartlibrary.app.model.UserAccount;
import com.smartlibrary.app.model.Reader;
import com.smartlibrary.app.repository.RepositoryProvider;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.Hero;
import com.smartlibrary.app.ui.components.MenuRows;
import com.smartlibrary.app.ui.components.Rows;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.utils.SessionManager;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.PatronViewModel;

import java.util.HashMap;
import java.util.Map;

/** Hồ sơ cá nhân (Sinh viên) hoặc Hồ sơ thủ thư — cùng một màn hình, khác nội dung theo vai trò. */
public class ProfileFragment extends BaseFragment {
    /** Tuỳ chọn hiển thị cục bộ trong phiên (không phải dữ liệu nghiệp vụ). */
    private static final Map<String, Boolean> PREFS = new HashMap<>();
    private FragmentScrollBinding b;

    @Override protected boolean topLevel() { return !admin(); }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentScrollBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        boolean admin = admin();
        UserAccount u = SessionManager.get().user();
        b.bar.getRoot().setVisibility(admin ? View.VISIBLE : View.GONE);
        if (admin) TopBar.setup(b.bar, true, "Hồ sơ thủ thư", 0, v -> back());
        else b.scrollRoot.setBackgroundColor(Ui.color(requireContext(), R.color.sl_white));
        String dn = u.displayName == null || u.displayName.trim().isEmpty() ? "?" : u.displayName.trim();
        String initials = dn.substring(dn.lastIndexOf(' ') + 1, dn.lastIndexOf(' ') + 2).toUpperCase();
        ViewHeroBinding hero = Hero.add(b.scrollHero, admin, initials, u.displayName, admin ? (u.remote ? "Quản trị viên" : "Thủ thư lưu thông") : "");
        hero.getRoot().setPadding(0, Ui.dp(requireContext(), admin ? 4 : 20), 0, Ui.dp(requireContext(), 30));
        LinearLayout p = b.scrollContent;
        if (admin && u.remote) {
            // Tài khoản thật từ GET /api/v1/auth/me — không có mã thủ thư/quầy/ca trên Backend.
            LinearLayout rows = Steps.infoCard(p, 0);
            Rows.mono(rows, "Tên đăng nhập", u.loginId);
            Rows.add(rows, "Vai trò", "Quản trị viên (ADMIN)");
            Rows.add(rows, "Trạng thái", u.status);
        } else if (admin) {
            LinearLayout rows = Steps.infoCard(p, 0);
            Rows.mono(rows, "Mã thủ thư", u.staffCode);
            Rows.add(rows, "Quầy", u.desk);
            Rows.mono(rows, "Đầu đọc", "READER-01");
            Rows.add(rows, "Ca làm việc", u.shift);
        } else {
            PatronViewModel vm = new ViewModelProvider(this).get(PatronViewModel.class);
            if (u.remote && RepositoryProvider.isRemoteStudents()) {
                // Hồ sơ do Backend xác định theo tài khoản đã xác thực (GET /api/v1/students/me).
                LinearLayout rows = Steps.infoCard(p, 0);
                Steps.caption(rows, "Đang tải hồ sơ…");
                vm.reader.observe(getViewLifecycleOwner(), r -> {
                    if (r == null) return;
                    rows.removeAllViews();
                    if (!r.isOk()) { Steps.note(rows, r.message, Steps.Tone.RED); return; }
                    Reader me = r.data;
                    hero.heroName.setText(me.fullName);
                    hero.heroSub.setText(me.studentCode + (me.classDepartment == null ? "" : " · " + me.classDepartment));
                    Rows.mono(rows, "MSSV", me.studentCode);
                    Rows.add(rows, "Họ và tên", me.fullName);
                    Rows.add(rows, "Ngày sinh", Fmt.isoDate(me.dateOfBirth));
                    Rows.add(rows, "Lớp / Khoa", me.classDepartment == null ? "—" : me.classDepartment);
                    Rows.mono(rows, "Tên đăng nhập", u.loginId);
                });
                vm.me();
            } else {
                vm.reader.observe(getViewLifecycleOwner(), r -> {
                    if (r != null && r.isOk()) hero.heroSub.setText(r.data.studentCode + " · Khoa " + r.data.faculty);
                });
                vm.card.observe(getViewLifecycleOwner(), r -> { if (r != null && r.isOk()) Hero.photo(hero, r.data.photoUri); });
                vm.get(u.readerId);
            }
            LinearLayout menu = MenuRows.group(p, 0);
            MenuRows.link(menu, R.drawable.ic_badge, "Thẻ & bảo mật", true, v -> go(R.id.myCard));
            MenuRows.link(menu, R.drawable.ic_wallet, "Số dư & giao dịch", true, v -> go(R.id.wallet));
            MenuRows.link(menu, R.drawable.ic_history, "Lịch sử mượn", true, v -> go(R.id.loanHistory));
        }
        Steps.section(p, "CÀI ĐẶT").setTextColor(Ui.color(requireContext(), R.color.sl_text_muted));
        LinearLayout set = MenuRows.group(p, 0);
        String[][] items = admin
                ? new String[][]{{"beep", "Âm báo khi kết nối thẻ"}, {"eject", "Tự ngắt kết nối sau giao dịch"}, {"rcpt", "In biên lai giấy"}, {"lock", "Khóa phiên sau 5 phút không thao tác"}}
                : new String[][]{{"due", "Nhắc hạn trả sách"}, {"news", "Thông báo sách mới"}, {"bio", "Đăng nhập bằng vân tay"}};
        for (String[] it : items) {
            boolean on = PREFS.containsKey(it[0]) ? PREFS.get(it[0]) : !it[0].equals("news") && !it[0].equals("rcpt");
            MenuRows.toggle(set, it[1], on, !admin, x -> PREFS.put(it[0], x));
        }
        MenuRows.link(set, R.drawable.ic_settings, "Cài đặt & Chế độ Demo", !admin, v -> go(R.id.settings));
        MaterialButton out = new MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        out.setText(R.string.logout);
        out.setTextColor(Ui.color(requireContext(), R.color.sl_red));
        out.setStrokeColor(android.content.res.ColorStateList.valueOf(Ui.color(requireContext(), R.color.sl_red_border)));
        out.setCornerRadius(Ui.dp(requireContext(), 14));
        out.setMinHeight(Ui.dp(requireContext(), 48));
        out.setOnClickListener(v -> new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Đăng xuất?")
                .setMessage(u.remote ? "Thông tin đăng nhập sẽ bị xóa khỏi ứng dụng. Bạn cần nhập lại mật khẩu để tiếp tục." : "Bạn sẽ quay lại màn hình đăng nhập. Dữ liệu demo vẫn được giữ trong phiên này.")
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Đăng xuất", (d, w) -> logout())
                .show());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(requireContext(), 22);
        p.addView(out, lp);
        Ui.stagger(p, 60);
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; }
}
