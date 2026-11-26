package com.smartlibrary.app.ui.admin.reconciliation;

import android.graphics.Typeface;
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
import com.smartlibrary.app.model.ReconIssue;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.Entity;
import com.smartlibrary.app.ui.components.Pills;
import com.smartlibrary.app.ui.components.StateView;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.ReconViewModel;

/**
 * Chi tiết đối soát (Flow 11): so sánh bộ đếm trên thẻ và nhật ký.
 * "Kiểm tra lại" chỉ đọc lại thẻ — không bao giờ tự sửa số liệu cho khớp.
 */
public class ReconDetailFragment extends BaseFragment {
    private FragmentScrollBinding b;
    private ReconViewModel vm;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentScrollBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        String id = arg("id");
        TopBar.setup(b.bar, true, "Chi tiết đối soát", 0, v -> back());
        vm = new ViewModelProvider(this).get(ReconViewModel.class);
        StateView state = new StateView(b.scrollState, () -> vm.get(id));
        state.loading();
        vm.issue.observe(getViewLifecycleOwner(), r -> {
            if (r == null) return;
            if (!r.isOk()) { state.error(r.message); return; }
            state.content();
            render(r.data, false);
        });
        vm.busy().observe(getViewLifecycleOwner(), busy -> {
            if (busy) {
                b.scrollProc.procTitle.setText("Đang đọc lại thẻ và đối chiếu nhật ký…");
                b.scrollProc.procSub.setText("Backend → CardGateway");
                Ui.fadeIn(b.scrollProc.getRoot());
            } else b.scrollProc.getRoot().setVisibility(View.GONE);
        });
        vm.checked().observe(getViewLifecycleOwner(), e -> {
            Result<ReconIssue> r = e.take();
            if (r == null) return;
            if (r.isOk()) render(r.data, true); else error(r.message);
        });
        observeData(() -> vm.get(id));
    }

    private void cmpRow(LinearLayout t, String k, String a, String bb, boolean header) {
        LinearLayout row = new LinearLayout(requireContext());
        int pad = Ui.dp(requireContext(), 12);
        row.setPadding(Ui.dp(requireContext(), 14), pad, Ui.dp(requireContext(), 14), pad);
        boolean diff = !header && !a.equals(bb) && !"—".equals(a);
        if (header) row.setBackgroundColor(Ui.color(requireContext(), R.color.sl_bg_note));
        else if (diff) row.setBackgroundColor(Ui.color(requireContext(), R.color.sl_red_soft));
        String[] vals = {k, a, bb, header ? "" : (diff ? "✕" : ("—".equals(a) ? "?" : "✓"))};
        float[] w = {1.2f, 1f, 1f, 0.3f};
        for (int i = 0; i < 4; i++) {
            TextView tv = new TextView(requireContext());
            tv.setText(vals[i]);
            tv.setTextSize(header ? 11 : 13);
            tv.setTextColor(Ui.color(requireContext(), i == 0 || header ? R.color.sl_text_muted : R.color.sl_navy));
            if (i == 3) tv.setTextColor(Ui.color(requireContext(), diff ? R.color.sl_red : R.color.sl_green_text));
            if (i == 1 || i == 2) tv.setTypeface(header ? Typeface.DEFAULT_BOLD : Typeface.MONOSPACE);
            row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, w[i]));
        }
        t.addView(row);
    }

    private void render(ReconIssue r, boolean justChecked) {
        LinearLayout p = b.scrollContent;
        p.removeAllViews();
        TopBar.meta(b.bar, r.txId);
        boolean counter = r.kind == ReconIssue.Kind.COUNTER_MISMATCH;
        if (r.status == ReconIssue.Status.CONFIRMED) {
            TextView ok = Steps.note(p, r.resolution, Steps.Tone.GREEN);
            if (justChecked) Ui.pop(ok, 0);
        } else if (r.status == ReconIssue.Status.INVESTIGATING) {
            Steps.note(p, r.resolution, Steps.Tone.ADMIN);
        } else {
            String title = counter ? "Bộ đếm giao dịch không khớp" : "Kết quả giao dịch chưa xác định";
            String sub = r.resolution != null ? r.resolution : (counter
                    ? "Bộ đếm trên thẻ cao hơn nhật ký Backend. Có thể có giao dịch đã ghi lên thẻ nhưng chưa được ghi nhận."
                    : "Không nhận được phản hồi từ thẻ khi thực hiện " + r.txType.label.toLowerCase() + ". Cần đọc lại thẻ để xác nhận.");
            TextView bad = Steps.note(p, title + "\n" + sub, Steps.Tone.RED);
            Ui.shake(bad);
        }
        ItemEntityBinding e = Steps.entity(p);
        ((LinearLayout.LayoutParams) e.getRoot().getLayoutParams()).topMargin = Ui.dp(requireContext(), 12);
        Entity.text(e, (counter ? "Lệch bộ đếm" : r.txType.label) + " · " + r.readerName, r.cardNo + " · " + Fmt.time(r.detectedAt), false);
        e.entPill.setVisibility(View.VISIBLE);
        Pills.recon(e.entPill, r.status);
        e.getRoot().setOnClickListener(v -> go(R.id.cardDetail, args("id", r.cardId)));
        LinearLayout t = Steps.infoCard(p, 4);
        cmpRow(t, "TRƯỜNG", "TRÊN THẺ", "NHẬT KÝ", true);
        cmpRow(t, "Bộ đếm", r.cardCounter < 0 ? "—" : Fmt.counter(r.cardCounter), Fmt.counter(r.journalCounter), false);
        cmpRow(t, "Số dư", r.cardBalance < 0 ? "—" : Fmt.money(r.cardBalance), Fmt.money(r.journalBalance), false);
        cmpRow(t, "Giao dịch", r.txId, r.txId, false);
        Steps.section(p, "Diễn biến");
        LinearLayout tl = Steps.infoCard(p, 0);
        for (String line : r.timeline) {
            TextView tv = new TextView(requireContext());
            tv.setText("●  " + line);
            tv.setTextSize(13);
            tv.setTextColor(Ui.color(requireContext(), R.color.sl_navy));
            int pad = Ui.dp(requireContext(), 12);
            tv.setPadding(Ui.dp(requireContext(), 14), pad, pad, pad);
            tl.addView(tv);
        }
        Steps.note(p, "Hệ thống không tự động thay đổi bộ đếm hoặc số dư để khớp. Chỉ xác nhận khi có bằng chứng trong lịch sử trên thẻ.", Steps.Tone.GRAY);
        boolean open = r.status == ReconIssue.Status.OPEN || r.status == ReconIssue.Status.STILL_MISMATCH;
        Ui.show(b.scrollFooter, open);
        b.scrollSecondary.setVisibility(View.VISIBLE);
        b.scrollSecondary.setText("Chuyển điều tra");
        b.scrollSecondary.setOnClickListener(v -> vm.escalate(r.id));
        b.scrollPrimary.setText("Kiểm tra lại");
        b.scrollPrimary.setOnClickListener(v -> vm.recheck(r.id));
        if (justChecked) toast(r.status == ReconIssue.Status.STILL_MISMATCH ? "Vẫn chênh lệch — không tự điều chỉnh" : r.status.label);
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; }
}
