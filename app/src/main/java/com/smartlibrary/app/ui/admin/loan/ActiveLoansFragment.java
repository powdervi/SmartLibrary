package com.smartlibrary.app.ui.admin.loan;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentListBinding;
import com.smartlibrary.app.demo.LibraryRules;
import com.smartlibrary.app.model.Loan;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.Entity;
import com.smartlibrary.app.ui.components.ListAdapterKit;
import com.smartlibrary.app.ui.components.ListScreen;
import com.smartlibrary.app.ui.components.Pills;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.viewmodel.LoanViewModel;

/** Lượt mượn đang hoạt động. */
public class ActiveLoansFragment extends BaseFragment {
    private FragmentListBinding b;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentListBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        TopBar.setup(b.bar, true, "Lượt mượn đang hoạt động", 0, v -> back());
        LoanViewModel vm = new ViewModelProvider(this).get(LoanViewModel.class);
        long now = System.currentTimeMillis();
        ListAdapterKit<Loan> adapter = new ListAdapterKit<Loan>(l -> l.id, l -> l.dueAt + l.readerName, (e, l) -> {
            Entity.cover(e, l.coverBg, l.coverFg, l.bookTitle);
            Entity.text(e, l.bookTitle, l.readerName + " · hạn " + Fmt.date(l.dueAt), false);
            Entity.meta(e, l.copyId, R.color.sl_text_hint);
            e.entMeta.setTypeface(android.graphics.Typeface.MONOSPACE);
            e.entPill.setVisibility(View.VISIBLE);
            if (l.isOverdue(now)) Pills.bad(e.entPill, "Quá hạn " + LibraryRules.overdueDays(l.dueAt, now) + " ngày");
            else if (l.dueAt - now <= 3 * LibraryRules.DAY) Pills.warn(e.entPill, "Sắp đến hạn");
            else Pills.ok(e.entPill, "Đúng hạn");
        }).onClick((l, e) -> go(R.id.loanDetail, args("id", l.id)));
        ListScreen<Loan> ls = new ListScreen<>(b, adapter)
                .chips(new String[][]{{"all", "Tất cả"}, {"overdue", "Quá hạn"}, {"soon", "Sắp đến hạn"}}, arg("filter"))
                .fab("Trả sách", v -> go(R.id.returnBook))
                .onQuery((q, f) -> vm.active(f));
        vm.loans.observe(getViewLifecycleOwner(), r -> ls.render(r, R.drawable.ic_book, "Không có lượt mượn", "Không có lượt mượn nào ở trạng thái này.",
                r != null && r.isOk() ? r.data.size() + " lượt mượn" : null));
        observeData(ls::reload);
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; }
}
