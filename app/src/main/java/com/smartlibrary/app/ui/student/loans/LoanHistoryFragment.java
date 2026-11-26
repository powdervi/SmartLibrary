package com.smartlibrary.app.ui.student.loans;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentListBinding;
import com.smartlibrary.app.demo.LibraryRules;
import com.smartlibrary.app.model.Loan;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.Entity;
import com.smartlibrary.app.ui.components.ListAdapterKit;
import com.smartlibrary.app.ui.components.Pills;
import com.smartlibrary.app.ui.components.StateView;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.StudentViewModel;

/** Lịch sử mượn (đã trả) của sinh viên. */
public class LoanHistoryFragment extends BaseFragment {
    private FragmentListBinding b;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentListBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        b.getRoot().setBackgroundColor(Ui.color(requireContext(), R.color.sl_white));
        TopBar.setup(b.bar, false, "Lịch sử mượn", 0, v -> back());
        StudentViewModel vm = new ViewModelProvider(this).get(StudentViewModel.class);
        ListAdapterKit<Loan> adapter = new ListAdapterKit<Loan>(l -> l.id, l -> l.returnedAt + "" + l.fine, (e, l) -> {
            Entity.cover(e, l.coverBg, l.coverFg, l.bookTitle);
            Entity.text(e, l.bookTitle, Fmt.shortDate(l.borrowedAt) + " → " + Fmt.date(l.returnedAt), false);
            e.entPill.setVisibility(View.VISIBLE);
            int late = LibraryRules.overdueDays(l.dueAt, l.returnedAt);
            if (late > 0) Pills.bad(e.entPill, "Trễ " + late + " ngày · phạt " + Fmt.money(l.fine));
            else Pills.ok(e.entPill, "Đúng hạn");
        }).onClick((l, e) -> go(R.id.loanDetail, args("id", l.id)));
        b.listRecycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        b.listRecycler.setAdapter(adapter);
        StateView state = new StateView(b.listState, vm::refresh);
        state.loading();
        vm.history.observe(getViewLifecycleOwner(), r -> {
            if (r == null) return;
            if (!r.isOk()) { state.error(r.message); return; }
            Ui.show(b.listCaption, true);
            b.listCaption.setText("Đã trả · " + r.data.size() + " lượt gần nhất");
            adapter.submitList(r.data);
            if (r.data.isEmpty()) state.empty(R.drawable.ic_history, "Chưa có lịch sử", "Các lượt mượn đã trả sẽ hiển thị tại đây.", null);
            else state.content();
        });
        observeData(vm::refresh);
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; }
}
