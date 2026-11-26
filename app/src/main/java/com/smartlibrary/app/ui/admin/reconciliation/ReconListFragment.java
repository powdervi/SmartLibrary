package com.smartlibrary.app.ui.admin.reconciliation;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentListBinding;
import com.smartlibrary.app.model.ReconIssue;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.Entity;
import com.smartlibrary.app.ui.components.ListAdapterKit;
import com.smartlibrary.app.ui.components.ListScreen;
import com.smartlibrary.app.ui.components.Pills;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.viewmodel.ReconViewModel;

import java.util.ArrayList;
import java.util.List;

/** Trung tâm đối soát. */
public class ReconListFragment extends BaseFragment {
    private FragmentListBinding b;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentListBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        TopBar.setup(b.bar, true, "Trung tâm đối soát", 0, v -> back());
        ReconViewModel vm = new ViewModelProvider(this).get(ReconViewModel.class);
        ListAdapterKit<ReconIssue> adapter = new ListAdapterKit<ReconIssue>(r -> r.id, r -> r.status + "" + r.checks, (e, r) -> {
            boolean ok = r.status == ReconIssue.Status.CONFIRMED;
            Entity.icon(e, r.kind == ReconIssue.Kind.COUNTER_MISMATCH ? R.drawable.ic_sync : R.drawable.ic_hourglass,
                    ok ? R.color.sl_green_text : R.color.sl_red, ok ? R.color.sl_ok_soft : R.color.sl_red_soft);
            String type = r.kind == ReconIssue.Kind.COUNTER_MISMATCH ? "Lệch bộ đếm" : "Kết quả không xác định";
            Entity.text(e, type + "  " + r.txId, r.readerName + " · " + r.cardNo + " · " + Fmt.time(r.detectedAt), false);
            e.entPill.setVisibility(View.VISIBLE);
            Pills.recon(e.entPill, r.status);
        }).onClick((r, e) -> go(R.id.reconDetail, args("id", r.id)));
        ListScreen<ReconIssue> ls = new ListScreen<>(b, adapter)
                .chips(new String[][]{{"all", "Tất cả"}, {"OPEN", "Cần đối soát"}, {"STILL_MISMATCH", "Vẫn chênh lệch"}, {"CONFIRMED", "Đã xác minh"}, {"INVESTIGATING", "Cần điều tra"}}, null);
        ls.onQuery((q, f) -> vm.list());
        vm.issues.observe(getViewLifecycleOwner(), r -> {
            if (r == null || !r.isOk()) { ls.render(r, 0, null, null, null); return; }
            List<ReconIssue> out = new ArrayList<>();
            int open = 0;
            for (ReconIssue x : r.data) {
                if (x.status != ReconIssue.Status.CONFIRMED) open++;
                if ("all".equals(ls.filter()) || x.status.name().equals(ls.filter())) out.add(x);
            }
            ls.render(Result.ok(out), R.drawable.ic_check_circle, "Không có mục nào", "Không có giao dịch ở trạng thái này.",
                    open + " mục cần xử lý · Hệ thống không tự điều chỉnh bộ đếm hoặc số dư.");
        });
        observeData(ls::reload);
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; }
}
