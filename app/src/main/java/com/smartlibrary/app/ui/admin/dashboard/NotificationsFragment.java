package com.smartlibrary.app.ui.admin.dashboard;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentListBinding;
import com.smartlibrary.app.model.Notice;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.Entity;
import com.smartlibrary.app.ui.components.ListAdapterKit;
import com.smartlibrary.app.ui.components.ListScreen;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.viewmodel.TransactionViewModel;

/** Thông báo cho thủ thư. */
public class NotificationsFragment extends BaseFragment {
    private FragmentListBinding b;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentListBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        TransactionViewModel vm = new ViewModelProvider(this).get(TransactionViewModel.class);
        TopBar.setup(b.bar, true, "Thông báo", 0, v -> back());
        TopBar.action(b.bar, R.drawable.ic_done_all, "Đánh dấu đã đọc", v -> vm.markAllRead());
        ListAdapterKit<Notice> adapter = new ListAdapterKit<Notice>(n -> n.id, n -> n.read + n.title, (e, n) -> {
            int color = "error".equals(n.level) ? R.color.sl_red : ("warning".equals(n.level) ? R.color.sl_amber : R.color.sl_blue);
            Entity.icon(e, "error".equals(n.level) ? R.drawable.ic_error : ("warning".equals(n.level) ? R.drawable.ic_schedule : R.drawable.ic_info),
                    color, n.read ? R.color.sl_bg_gray : R.color.sl_white);
            Entity.text(e, n.title, n.body, false);
            e.entSub.setMaxLines(2);
            Entity.amount(e, Fmt.clock(n.time), R.color.sl_text_hint, n.read ? "" : "●", R.color.sl_green);
            if (n.read) e.getRoot().setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFF8FAF9));
        }).onClick((n, e) -> {
            if (n.targetIssueId != null) go(R.id.reconDetail, args("id", n.targetIssueId));
            else if (n.targetCardId != null) go(R.id.cardDetail, args("id", n.targetCardId));
        });
        ListScreen<Notice> ls = new ListScreen<>(b, adapter).onQuery((q, f) -> vm.notices());
        vm.notices.observe(getViewLifecycleOwner(), r -> {
            int unread = 0;
            if (r != null && r.isOk()) for (Notice n : r.data) if (!n.read) unread++;
            b.bar.barTitle.setText("Thông báo · " + unread + " mới");
            ls.render(r, R.drawable.ic_notifications, "Không có thông báo", "Mọi thứ đều ổn.", null);
        });
        observeData(ls::reload);
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; }
}
