package com.smartlibrary.app.ui.common;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentScrollBinding;
import com.smartlibrary.app.databinding.ItemEntityBinding;
import com.smartlibrary.app.demo.LibraryRules;
import com.smartlibrary.app.model.Loan;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.Entity;
import com.smartlibrary.app.ui.components.Pills;
import com.smartlibrary.app.ui.components.Rows;
import com.smartlibrary.app.ui.components.StateView;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.utils.SessionManager;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.LoanViewModel;

/** Chi tiết lượt mượn — dùng chung; sinh viên chỉ xem được lượt mượn của mình. */
public class LoanDetailFragment extends BaseFragment {
    private FragmentScrollBinding b;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentScrollBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        boolean admin = admin();
        if (!admin) b.scrollRoot.setBackgroundColor(Ui.color(requireContext(), R.color.sl_white));
        TopBar.setup(b.bar, admin, "Chi tiết lượt mượn", 0, v -> back());
        LoanViewModel vm = new ViewModelProvider(this).get(LoanViewModel.class);
        String id = arg("id");
        StateView state = new StateView(b.scrollState, () -> vm.get(id));
        state.loading();
        vm.loan.observe(getViewLifecycleOwner(), r -> {
            if (r == null) return;
            if (!r.isOk()) { state.error(r.message); return; }
            if (!admin && !r.data.readerId.equals(SessionManager.get().readerId())) {
                state.empty(R.drawable.ic_lock, "Không có quyền", "Bạn chỉ xem được lượt mượn của chính mình.", null);
                return;
            }
            state.content();
            render(r.data, admin);
        });
        observeData(() -> vm.get(id));
    }

    private void render(Loan l, boolean admin) {
        LinearLayout p = b.scrollContent;
        p.removeAllViews();
        long now = System.currentTimeMillis();
        boolean od = l.isOverdue(now);
        ItemEntityBinding head = Steps.entity(p);
        head.getRoot().setBackground(null);
        head.getRoot().setElevation(0);
        Entity.cover(head, l.coverBg, l.coverFg, l.bookTitle);
        head.entCover.getLayoutParams().width = Ui.dp(requireContext(), 84);
        head.entCover.getLayoutParams().height = Ui.dp(requireContext(), 120);
        head.entCover.setCompact(true, true);
        head.entCover.setOnClickListener(v -> go(admin ? R.id.adminBookDetail : R.id.bookDetail, args("id", l.bookId)));
        Entity.text(head, l.bookTitle, l.bookAuthor, false);
        head.entTitle.setTextSize(18);
        head.entPill.setVisibility(View.VISIBLE);
        if (!l.isActive()) {
            int late = LibraryRules.overdueDays(l.dueAt, l.returnedAt);
            if (late > 0) Pills.bad(head.entPill, "Đã trả · trễ " + late + " ngày"); else Pills.ok(head.entPill, "Đã trả đúng hạn");
        } else if (od) Pills.bad(head.entPill, "Quá hạn " + LibraryRules.overdueDays(l.dueAt, now) + " ngày");
        else Pills.ok(head.entPill, "Còn " + Math.max(0, (l.dueAt - now + LibraryRules.DAY - 1) / LibraryRules.DAY) + " ngày");
        Ui.slideIn(head.getRoot(), 0);

        if (l.isActive()) {
            LinearLayout tl = Steps.infoCard(p, 18);
            int pad = Ui.dp(requireContext(), 16);
            tl.setPadding(pad, pad, pad, pad);
            tl.setShowDividers(LinearLayout.SHOW_DIVIDER_NONE);
            Rows.receipt(tl, "Mượn " + Fmt.date(l.borrowedAt), "Hạn " + Fmt.date(l.dueAt), 0, false);
            LinearProgressIndicator pr = new LinearProgressIndicator(requireContext());
            pr.setTrackThickness(Ui.dp(requireContext(), 8));
            pr.setTrackCornerRadius(Ui.dp(requireContext(), 4));
            pr.setTrackColor(Ui.color(requireContext(), R.color.sl_bg_gray));
            pr.setIndicatorColor(Ui.color(requireContext(), od ? R.color.sl_red : R.color.sl_green));
            tl.addView(pr);
            int used = (int) Math.min(100, (now - l.borrowedAt) * 100 / (l.dueAt - l.borrowedAt));
            pr.setProgressCompat(used, true);
            long days = Math.max(0, (now - l.borrowedAt) / LibraryRules.DAY);
            Steps.caption(tl, "Hôm nay " + Fmt.date(now) + " · đã mượn " + days + "/14 ngày").setGravity(android.view.Gravity.CENTER);
            Ui.slideIn(tl, 60);
        }
        LinearLayout rows = Steps.infoCard(p, 14);
        Rows.mono(rows, "Mã bản sao", l.copyId);
        if (admin) Rows.add(rows, "Bạn đọc", l.readerName);
        Rows.add(rows, "Ngày mượn", Fmt.time(l.borrowedAt));
        Rows.add(rows, "Hạn trả", Fmt.date(l.dueAt));
        if (!l.isActive()) {
            Rows.add(rows, "Ngày trả", Fmt.time(l.returnedAt));
            Rows.add(rows, "Phí phạt", Fmt.money(l.fine), l.fine > 0 ? R.color.sl_red : 0, false);
            if (l.fine > 0) {
                Rows.add(rows, "Trừ từ số dư", Fmt.money(l.finePaidFromBalance));
                Rows.add(rows, "Ghi vào nợ", Fmt.money(l.fineToDebt));
            }
        } else if (od) {
            Rows.add(rows, "Quá hạn", Fmt.duration(now - l.dueAt), R.color.sl_red, false);
            Rows.add(rows, "Phạt tạm tính", Fmt.money(LibraryRules.fineForDays(LibraryRules.overdueDays(l.dueAt, now))), R.color.sl_red, false);
        }
        if (l.borrowTxId != null) Rows.mono(rows, "Giao dịch mượn", l.borrowTxId);
        if (l.returnTxId != null) Rows.mono(rows, "Giao dịch trả", l.returnTxId);
        Ui.slideIn(rows, 100);
        if (l.isActive()) {
            Steps.note(p, od ? "Lượt mượn quá hạn đang chặn quyền mượn mới. Phạt được chốt khi trả sách (2.000đ/ngày, làm tròn lên)."
                    : "Trả sau hạn sẽ bị tính phạt 2.000đ/ngày (làm tròn lên theo ngày). Có sách quá hạn sẽ tạm khóa quyền mượn mới.",
                    od ? Steps.Tone.RED : Steps.Tone.AMBER);
        }
        Ui.show(b.scrollFooter, true);
        if (admin) {
            b.scrollSecondary.setVisibility(View.VISIBLE);
            b.scrollSecondary.setText("Nhắc trả");
            b.scrollSecondary.setOnClickListener(v -> toast("Đã gửi nhắc trả tới " + l.readerName + " (mô phỏng)"));
            b.scrollPrimary.setText(l.isActive() ? "Trả sách" : "Xem thẻ");
            b.scrollPrimary.setOnClickListener(v -> {
                if (l.isActive()) go(R.id.returnBook, args("card", l.cardId, "loan", l.id));
                else go(R.id.cardDetail, args("id", l.cardId));
            });
            Ui.show(b.scrollSecondary, l.isActive());
        } else {
            b.scrollPrimary.setText("Xem lịch sử mượn");
            b.scrollPrimary.setBackgroundTintList(requireContext().getColorStateList(R.color.btn_student));
            b.scrollPrimary.setOnClickListener(v -> go(R.id.loanHistory));
        }
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; }
}
