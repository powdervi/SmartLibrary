package com.smartlibrary.app.ui.admin.reader;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentScrollBinding;
import com.smartlibrary.app.databinding.ItemEntityBinding;
import com.smartlibrary.app.databinding.ViewHeroBinding;
import com.smartlibrary.app.model.Loan;
import com.smartlibrary.app.model.Reader;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.repository.RepositoryProvider;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.Entity;
import com.smartlibrary.app.ui.components.Hero;
import com.smartlibrary.app.ui.components.Pills;
import com.smartlibrary.app.ui.components.Rows;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.PatronViewModel;

import java.util.List;

/**
 * Hồ sơ bạn đọc: thông tin, thẻ thư viện, sách đang mượn.
 * Remote: thông tin từ GET /api/v1/students/{id}; phần Thẻ/Mượn chưa tích hợp Backend nên KHÔNG
 * hiển thị dữ liệu mô phỏng cạnh hồ sơ thật.
 */
public class PatronDetailFragment extends BaseFragment {
    private FragmentScrollBinding b;
    private ViewHeroBinding hero;
    private LinearLayout info, accountBox, cardBox, loans;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentScrollBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        String id = arg("id");
        TopBar.setup(b.bar, true, "Hồ sơ bạn đọc", 0, v -> back());
        TopBar.action(b.bar, R.drawable.ic_edit, "Sửa", v -> go(R.id.patronForm, args("id", id)));
        hero = Hero.add(b.scrollHero, true, "", "", "");
        LinearLayout p = b.scrollContent;
        info = Steps.infoCard(p, 0);
        accountBox = new LinearLayout(requireContext());
        accountBox.setOrientation(LinearLayout.VERTICAL);
        p.addView(accountBox);
        Steps.section(p, "Thẻ thư viện");
        cardBox = new LinearLayout(requireContext());
        cardBox.setOrientation(LinearLayout.VERTICAL);
        p.addView(cardBox);
        Steps.section(p, "Sách đang mượn");
        loans = new LinearLayout(requireContext());
        loans.setOrientation(LinearLayout.VERTICAL);
        p.addView(loans);
        if (RepositoryProvider.isRemoteStudents()) {
            Steps.note(cardBox, "Danh sách thẻ của sinh viên chưa tích hợp Backend. Phát hành thẻ mới cần thẻ trắng trong Đầu đọc (Card Session).", Steps.Tone.AMBER);
            com.google.android.material.button.MaterialButton issue = (com.google.android.material.button.MaterialButton)
                    getLayoutInflater().inflate(R.layout.btn_outline, cardBox, false);
            issue.setText("Phát hành thẻ");
            issue.setIconResource(R.drawable.ic_card);
            issue.setOnClickListener(v -> go(R.id.remoteIssueCard, args("id", id)));
            cardBox.addView(issue);
            Steps.note(loans, "Mượn/trả chưa tích hợp Backend ở Phase 1.", Steps.Tone.AMBER);
        }
        PatronViewModel vm = new ViewModelProvider(this).get(PatronViewModel.class);
        vm.reader.observe(getViewLifecycleOwner(), r -> {
            if (r == null) return;
            if (r.isOk()) bindReader(r.data);
            else bindError(r.message);
        });
        vm.card.observe(getViewLifecycleOwner(), r -> { if (r != null) bindCard(r.isOk() ? r.data : null, id); });
        vm.loans.observe(getViewLifecycleOwner(), r -> { if (r != null && r.isOk()) bindLoans(r.data); });
        observeData(() -> vm.get(id));
    }

    private void bindError(String message) {
        hero.heroInitials.setText("!");
        hero.heroName.setText("Không tải được hồ sơ");
        hero.heroSub.setText("");
        info.removeAllViews();
        Steps.note(info, message, Steps.Tone.RED);
    }

    private void bindReader(Reader r) {
        hero.heroInitials.setText(r.initials());
        hero.heroName.setText(r.fullName);
        info.removeAllViews();
        if (RepositoryProvider.isRemoteStudents()) {
            hero.heroSub.setText(r.classDepartment == null ? "Sinh viên" : "Sinh viên · " + r.classDepartment);
            Rows.mono(info, "MSSV", r.studentCode);
            Rows.add(info, "Họ và tên", r.fullName);
            Rows.add(info, "Ngày sinh", Fmt.isoDate(r.dateOfBirth));
            Rows.add(info, "Lớp / Khoa", dash(r.classDepartment));
            Rows.add(info, "Tài khoản đăng nhập", r.userId == null ? "Chưa có tài khoản" : "Đã có tài khoản");
            Rows.add(info, "Cập nhật", Fmt.isoInstant(r.updatedAt));
            bindAccount(r);
            return;
        }
        hero.heroSub.setText("Sinh viên · " + r.cohort);
        Rows.mono(info, "MSSV", r.studentCode);
        Rows.add(info, "Khoa", r.faculty);
        Rows.add(info, "Email", r.email);
        Rows.add(info, "Số điện thoại", r.phone);
    }

    /** Trạng thái tài khoản đăng nhập + nút "Cấp tài khoản" (POST /api/v1/users) khi hồ sơ chưa liên kết. */
    private void bindAccount(Reader r) {
        accountBox.removeAllViews();
        if (RepositoryProvider.userAccounts() == null) return;
        if (r.userId != null) {
            Steps.note(accountBox, "Sinh viên đã có tài khoản đăng nhập (STUDENT).", Steps.Tone.GREEN);
            return;
        }
        com.google.android.material.button.MaterialButton btn = (com.google.android.material.button.MaterialButton)
                getLayoutInflater().inflate(R.layout.btn_outline, accountBox, false);
        btn.setText("Cấp tài khoản");
        btn.setIconResource(R.drawable.ic_person_add);
        btn.setOnClickListener(v -> go(R.id.studentAccount, args("id", r.id)));
        accountBox.addView(btn);
    }

    private static String dash(String s) { return s == null || s.isEmpty() ? "—" : s; }

    private void bindCard(SmartCard c, String readerId) {
        cardBox.removeAllViews();
        if (c == null) {
            LinearLayout box = new LinearLayout(requireContext());
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
            box.setBackgroundResource(R.drawable.bg_dashed_box);
            int pad = Ui.dp(requireContext(), 18);
            box.setPadding(pad, pad, pad, pad);
            cardBox.addView(box);
            TextView t = Steps.section(box, "Chưa có thẻ thư viện");
            t.setGravity(android.view.Gravity.CENTER);
            Steps.caption(box, "Phát hành thẻ thông minh để bạn đọc có thể mượn, trả sách và nạp tiền.").setGravity(android.view.Gravity.CENTER);
            com.google.android.material.button.MaterialButton btn = (com.google.android.material.button.MaterialButton) getLayoutInflater().inflate(R.layout.btn_admin, box, false);
            btn.setText("Phát hành thẻ");
            btn.setOnClickListener(v -> go(R.id.issueCard, args("reader", readerId)));
            box.addView(btn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return;
        }
        ItemEntityBinding e = Steps.entity(cardBox);
        e.entCardMini.setVisibility(View.VISIBLE);
        Entity.text(e, c.cardNo, "Đang mượn " + c.borrowedCopies.size() + " · Nợ " + Fmt.money(c.debt) + " · Số dư " + Fmt.money(c.balance), false);
        e.entTitle.setTypeface(android.graphics.Typeface.MONOSPACE);
        e.entPill.setVisibility(View.VISIBLE);
        Pills.card(e.entPill, c.status);
        e.getRoot().setOnClickListener(v -> go(R.id.cardDetail, args("id", c.id)));
    }

    private void bindLoans(List<Loan> list) {
        loans.removeAllViews();
        if (list.isEmpty()) Steps.caption(loans, "Không có sách đang mượn.");
        long now = System.currentTimeMillis();
        for (Loan l : list) {
            ItemEntityBinding e = Steps.entity(loans);
            Entity.cover(e, l.coverBg, l.coverFg, l.bookTitle);
            Entity.text(e, l.bookTitle, l.copyId + " · hạn " + Fmt.date(l.dueAt), false);
            e.entPill.setVisibility(View.VISIBLE);
            if (l.isOverdue(now)) Pills.bad(e.entPill, "Quá hạn"); else Pills.ok(e.entPill, "Đang mượn");
            e.getRoot().setOnClickListener(v -> go(R.id.loanDetail, args("id", l.id)));
        }
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; }
}
