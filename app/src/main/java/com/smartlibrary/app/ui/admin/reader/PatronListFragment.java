package com.smartlibrary.app.ui.admin.reader;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentListBinding;
import com.smartlibrary.app.model.Reader;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.Entity;
import com.smartlibrary.app.ui.components.ListAdapterKit;
import com.smartlibrary.app.ui.components.ListScreen;
import com.smartlibrary.app.ui.components.Pills;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.viewmodel.PatronViewModel;

/** Danh sách bạn đọc. */
public class PatronListFragment extends BaseFragment {
    private FragmentListBinding b;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentListBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        TopBar.setup(b.bar, true, "Bạn đọc", 0, v -> back());
        TopBar.action(b.bar, R.drawable.ic_person_add, "Thêm bạn đọc", v -> go(R.id.patronForm));
        PatronViewModel vm = new ViewModelProvider(this).get(PatronViewModel.class);
        ListAdapterKit<Reader> adapter = new ListAdapterKit<Reader>(r -> r.id,
                r -> r.fullName + r.cardStatus + r.activeLoans + r.debt + r.faculty, (e, r) -> {
            Entity.avatar(e, r.initials(), true);
            Entity.text(e, r.fullName, r.studentCode + " · " + r.faculty, false);
            e.entPill.setVisibility(View.VISIBLE);
            if (r.cardStatus == null) Pills.neutral(e.entPill, "Chưa có thẻ");
            else Pills.card(e.entPill, r.cardStatus);
        }).onClick((r, e) -> go(R.id.patronDetail, args("id", r.id)));
        ListScreen<Reader> ls = new ListScreen<>(b, adapter)
                .search("Tìm theo tên, MSSV, mã thẻ")
                .chips(new String[][]{{"all", "Tất cả"}, {"card", "Có thẻ"}, {"nocard", "Chưa có thẻ"}}, null)
                .fab("Thêm bạn đọc", v -> go(R.id.patronForm))
                .onQuery(vm::list);
        vm.readers.observe(getViewLifecycleOwner(), r -> ls.render(r, R.drawable.ic_groups, "Không tìm thấy bạn đọc", "Thử từ khóa khác.", null));
        observeData(ls::reload);
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; }
}
