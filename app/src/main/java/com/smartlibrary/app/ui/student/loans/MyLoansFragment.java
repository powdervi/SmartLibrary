package com.smartlibrary.app.ui.student.loans;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentScrollBinding;
import com.smartlibrary.app.databinding.ItemLoanCardBinding;
import com.smartlibrary.app.demo.LibraryRules;
import com.smartlibrary.app.model.Loan;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.StateView;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.StudentViewModel;

import java.util.List;

/** "Sách của tôi" — lượt mượn hiện tại của sinh viên đang đăng nhập. */
public class MyLoansFragment extends BaseFragment {
    private FragmentScrollBinding b;

    @Override protected boolean topLevel() { return true; }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentScrollBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        b.scrollRoot.setBackgroundColor(Ui.color(requireContext(), R.color.sl_white));
        TopBar.centered(b.bar, false, "Sách của tôi");
        StudentViewModel vm = new ViewModelProvider(this).get(StudentViewModel.class);
        StateView state = new StateView(b.scrollState, vm::refresh);
        state.loading();
        vm.active.observe(getViewLifecycleOwner(), r -> {
            if (r == null) return;
            if (!r.isOk()) { state.error(r.message); return; }
            state.content();
            render(r.data);
        });
        observeData(vm::refresh);
    }

    static void bindLoanCard(ItemLoanCardBinding c, Loan l, long now) {
        android.content.Context ctx = c.getRoot().getContext();
        c.lcCover.setBook(l.coverBg, l.coverFg, l.bookTitle, null);
        c.lcCover.setCompact(true, true);
        c.lcTitle.setText(l.bookTitle);
        c.lcSub.setText(l.bookAuthor + " · " + l.copyId);
        c.lcDue.setText("Hạn " + Fmt.shortDate(l.dueAt));
        boolean od = l.isOverdue(now);
        long left = (l.dueAt - now + LibraryRules.DAY - 1) / LibraryRules.DAY;
        int color = od ? R.color.sl_red : (left <= 3 ? R.color.sl_amber : R.color.sl_green);
        c.lcLeft.setText(od ? "Quá hạn " + LibraryRules.overdueDays(l.dueAt, now) + " ngày" : "Còn " + left + " ngày");
        c.lcLeft.setTextColor(Ui.color(ctx, color));
        int used = (int) Math.min(100, Math.max(0, (now - l.borrowedAt) * 100 / (l.dueAt - l.borrowedAt)));
        c.lcProgress.setIndicatorColor(Ui.color(ctx, color));
        c.lcProgress.setProgressCompat(used, true);
    }

    private void render(List<Loan> loans) {
        ViewGroup p = b.scrollContent;
        p.removeAllViews();
        long now = System.currentTimeMillis();
        View head = LayoutInflater.from(requireContext()).inflate(R.layout.item_menu, p, false);
        ((android.widget.TextView) head.findViewById(R.id.m_label)).setText("Đang mượn (" + loans.size() + "/" + LibraryRules.MAX_LOANS + ")");
        ((android.widget.TextView) head.findViewById(R.id.m_label)).setTextColor(Ui.color(requireContext(), R.color.sl_green_heading));
        ((android.widget.TextView) head.findViewById(R.id.m_label)).setTextSize(20);
        head.findViewById(R.id.m_icon).setVisibility(View.GONE);
        android.widget.TextView link = head.findViewById(R.id.m_value);
        link.setVisibility(View.VISIBLE);
        link.setText("Lịch sử");
        link.setTextColor(Ui.color(requireContext(), R.color.sl_green_text));
        head.findViewById(R.id.m_chevron).setVisibility(View.GONE);
        head.setPadding(0, 0, 0, 0);
        head.setOnClickListener(v -> go(R.id.loanHistory));
        p.addView(head);
        com.google.android.material.progressindicator.LinearProgressIndicator bar =
                new com.google.android.material.progressindicator.LinearProgressIndicator(requireContext());
        bar.setTrackThickness(Ui.dp(requireContext(), 6));
        bar.setTrackCornerRadius(Ui.dp(requireContext(), 3));
        bar.setIndicatorColor(Ui.color(requireContext(), R.color.sl_green));
        bar.setTrackColor(Ui.color(requireContext(), R.color.sl_bg_gray));
        p.addView(bar);
        bar.setProgressCompat(loans.size() * 100 / LibraryRules.MAX_LOANS, true);
        Steps.gap(p, 16);
        if (loans.isEmpty()) Steps.caption(p, "Bạn chưa mượn cuốn sách nào. Khám phá kho sách và mượn tại quầy thủ thư.");
        int i = 0;
        for (Loan l : loans) {
            ItemLoanCardBinding c = ItemLoanCardBinding.inflate(getLayoutInflater(), p, true);
            bindLoanCard(c, l, now);
            c.getRoot().setOnClickListener(v -> go(R.id.loanDetail, args("id", l.id)));
            Ui.slideIn(c.getRoot(), 60L * i++);
        }
        Steps.note(p, "Thời hạn mượn 14 ngày · Tối đa 5 cuốn cùng lúc · Phạt quá hạn 2.000đ/ngày. Mượn/trả thực hiện tại quầy với thẻ thư viện.", Steps.Tone.GRAY);
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; }
}
