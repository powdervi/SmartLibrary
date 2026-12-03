package com.smartlibrary.app.ui.admin.card;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.GridLayout;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentScrollBinding;
import com.smartlibrary.app.databinding.ItemQuickBinding;
import com.smartlibrary.app.model.CardLogEntry;
import com.smartlibrary.app.model.CardStatus;
import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.Dialogs;
import com.smartlibrary.app.ui.components.Hero;
import com.smartlibrary.app.ui.components.Rows;
import com.smartlibrary.app.ui.components.SmartCardView;
import com.smartlibrary.app.ui.components.StateView;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.CardViewModel;

/** Chi tiết thẻ thông minh + toàn bộ thao tác vòng đời thẻ. */
public class CardDetailFragment extends BaseFragment {
    private FragmentScrollBinding b;
    private CardViewModel vm;
    private SmartCardView cardView;
    private boolean entered;
    /** Lần cuối đọc hồ sơ trực tiếp từ chip trong phiên này (0 = đang hiển thị dữ liệu MySQL). */
    private long chipReadAt;
    private boolean chipMatches;
    private boolean readingChip;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentScrollBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        String id = arg("id");
        TopBar.setup(b.bar, true, "Chi tiết thẻ", 0, v -> back());
        Hero.plain(b.scrollHero, true, 70);
        vm = new ViewModelProvider(this).get(CardViewModel.class);
        StateView state = new StateView(b.scrollState, () -> vm.get(id));
        state.loading();
        vm.card.observe(getViewLifecycleOwner(), r -> {
            if (r == null) return;
            if (!r.isOk()) { state.error(r.message); return; }
            state.content();
            render(r.data);
        });
        vm.op().observe(getViewLifecycleOwner(), e -> {
            Result<LibraryTransaction> r = e.take();
            if (r == null) return;
            if (r.isOk()) toast("Đã thu hồi thẻ · " + r.data.detail);
            else error(r.message);
        });
        vm.securedResult().observe(getViewLifecycleOwner(), e -> {
            Result<com.smartlibrary.app.model.CardProtectedData> r = e.take();
            if (r == null) return;
            readingChip = false;
            if (!r.isOk()) { error(r.message); return; }
            chipReadAt = r.data.readAt;
            chipMatches = !r.data.card.hasMismatch();
            toast("Đã đọc hồ sơ từ thẻ");
            vm.get(id);
        });
        vm.busy().observe(getViewLifecycleOwner(), busy -> {
            if (busy) {
                b.scrollProc.procTitle.setText(readingChip ? "CardGateway đang đọc hồ sơ từ thẻ…" : "Đang ghi trạng thái thu hồi…");
                Ui.fadeIn(b.scrollProc.getRoot());
            }
            else b.scrollProc.getRoot().setVisibility(View.GONE);
        });
        observeData(() -> vm.get(id));
    }

    private void action(GridLayout g, int icon, String label, boolean enabled, View.OnClickListener l) {
        ItemQuickBinding q = ItemQuickBinding.inflate(getLayoutInflater(), g, true);
        q.qIcon.setImageResource(icon);
        q.qLabel.setText(label);
        q.getRoot().setAlpha(enabled ? 1f : 0.42f);
        if (!enabled) {
            Ui.tint(q.qIcon, Ui.color(requireContext(), R.color.sl_key_pressed));
            q.qIcon.setImageTintList(android.content.res.ColorStateList.valueOf(Ui.color(requireContext(), R.color.sl_admin)));
        }
        q.getRoot().setOnClickListener(enabled ? l : v -> toast("Không khả dụng với trạng thái thẻ hiện tại"));
    }

    private void render(SmartCard c) {
        LinearLayout p = b.scrollContent;
        p.removeAllViews();
        if (cardView == null) cardView = new SmartCardView(requireContext());
        if (cardView.getParent() != null) ((ViewGroup) cardView.getParent()).removeView(cardView);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cl.topMargin = -Ui.dp(requireContext(), 78);
        p.addView(cardView, cl);
        cardView.bind(c);
        if (!entered) { entered = true; Ui.pop(cardView, 0); }
        String id = c.id;
        boolean dead = c.status == CardStatus.REVOKED || c.status == CardStatus.CANCELLED;
        if (dead) Steps.note(p, c.status == CardStatus.REVOKED ? "Thẻ đã thu hồi (" + c.revokeReason + "). Không thể mượn, trả sách hay ghi giao dịch thông thường."
                : "Thẻ đã bị hủy do nhập sai PUK 5 lần. Cần phát hành thẻ mới cho bạn đọc.", Steps.Tone.RED);
        if (c.status == CardStatus.PIN_BLOCKED) Steps.note(p, "PIN đang bị khóa. Mở khóa bằng PUK 8 chữ số.", Steps.Tone.RED);
        if (c.status == CardStatus.EXPIRED) Steps.note(p, "Thẻ đã hết hạn — không thể mượn sách. Gia hạn thẻ để tiếp tục.", Steps.Tone.AMBER);
        if (c.hasMismatch()) Steps.note(p, "Bộ đếm trên thẻ (" + Fmt.counter(c.counter) + ") khác nhật ký (" + Fmt.counter(c.journalCounter) + "). Xem Trung tâm đối soát.", Steps.Tone.AMBER)
                .setOnClickListener(v -> go(R.id.recon));
        if (c.status == CardStatus.UNISSUED) {
            Steps.note(p, "Thẻ trắng chưa được cá nhân hóa.", Steps.Tone.GRAY);
            com.google.android.material.button.MaterialButton issue = (com.google.android.material.button.MaterialButton) getLayoutInflater().inflate(R.layout.btn_admin, p, false);
            issue.setText("Phát hành thẻ này");
            issue.setOnClickListener(v -> go(R.id.issueCard, args("card", id)));
            p.addView(issue, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        } else {
            GridLayout g = new GridLayout(requireContext());
            g.setColumnCount(3);
            LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            gl.topMargin = Ui.dp(requireContext(), 16);
            p.addView(g, gl);
            boolean live = !dead;
            boolean blocked = c.status == CardStatus.PIN_BLOCKED;
            action(g, R.drawable.ic_edit, "Sửa hồ sơ", live && !blocked, v -> go(R.id.cardEdit, args("id", id, "mode", "profile")));
            action(g, R.drawable.ic_camera, "Cập nhật ảnh", live && !blocked, v -> go(R.id.cardEdit, args("id", id, "mode", "photo")));
            action(g, R.drawable.ic_key, "Đổi PIN", live && !blocked, v -> go(R.id.changePin, args("id", id)));
            action(g, R.drawable.ic_lock_open, "Mở khóa PUK", blocked, v -> go(R.id.puk, args("id", id)));
            action(g, R.drawable.ic_renew, "Gia hạn", live && !blocked, v -> go(R.id.renew, args("id", id)));
            action(g, R.drawable.ic_block, "Thu hồi", live, v -> Dialogs.confirm(requireContext(), R.drawable.ic_block, true,
                    "Thu hồi thẻ " + c.cardNo + "?", "Thẻ bị thu hồi sẽ không thể mượn, trả sách hay giao dịch. Thao tác không thể hoàn tác.",
                    "Thu hồi thẻ", new String[]{"Mất thẻ", "Tốt nghiệp", "Vi phạm nội quy", "Cấp lại thẻ mới"}, reason -> vm.revoke(id, reason)));
            action(g, R.drawable.ic_swap, "Mượn sách", live && !blocked, v -> go(R.id.borrow, args("card", id)));
            action(g, R.drawable.ic_assignment_return, "Trả sách", live && !blocked, v -> go(R.id.returnBook, args("card", id)));
            action(g, R.drawable.ic_wallet, "Nạp / Phạt", live && !blocked, v -> go(R.id.finance, args("card", id)));
        }
        LinearLayout readRow = Steps.infoCard(p, 16);
        boolean canRead = (c.status == CardStatus.ACTIVE || c.status == CardStatus.EXPIRED) && c.pinTriesLeft > 0;
        String readLabel = chipReadAt == 0 ? "Đang hiển thị dữ liệu Backend/MySQL"
                : "Đã đọc từ thẻ lúc " + Fmt.time(chipReadAt) + (chipMatches ? " · khớp nhật ký" : " · lệch nhật ký");
        com.smartlibrary.app.databinding.ItemMenuBinding m = com.smartlibrary.app.ui.components.MenuRows.link(readRow,
                chipReadAt == 0 ? R.drawable.ic_database : R.drawable.ic_contactless, readLabel, false, v -> {
                    if (!canRead) { toast("Không thể đọc thẻ: " + (c.pinTriesLeft <= 0 ? "PIN đã bị khóa" : "thẻ " + c.status.label.toLowerCase())); return; }
                    com.smartlibrary.app.ui.components.PinSheet.show(this, id, "Xác thực PIN để đọc hồ sơ trên thẻ", c.holderName,
                            token -> { readingChip = true; vm.readProtected(id, token); });
                });
        m.mLabel.setTextSize(12);
        m.mValue.setVisibility(View.VISIBLE);
        m.mValue.setText("Đọc từ thẻ");
        m.mValue.setTextColor(Ui.color(requireContext(), R.color.sl_admin));
        LinearLayout rows = Steps.infoCard(p, 12);
        Rows.mono(rows, "Mã thẻ", c.cardNo);
        Rows.add(rows, "Chủ thẻ", c.holderName);
        if (c.studentCode != null) Rows.mono(rows, "MSSV", c.studentCode);
        Rows.add(rows, "Ngày phát hành", Fmt.date(c.issuedAt));
        Rows.add(rows, "Hạn sử dụng", Fmt.date(c.expiresAt), c.status == CardStatus.EXPIRED ? R.color.sl_amber : 0, false);
        Rows.add(rows, "Số dư", Fmt.money(c.balance), R.color.sl_green_text, false);
        Rows.add(rows, "Nợ phạt", Fmt.money(c.debt), c.debt > 0 ? R.color.sl_red : 0, false);
        Rows.add(rows, "Sách mượn ghi trên thẻ", c.borrowedCopies.size() + "/5");
        Rows.mono(rows, "Bộ đếm thẻ / nhật ký", Fmt.counter(c.counter) + " / " + Fmt.counter(c.journalCounter));
        Rows.add(rows, "PIN", c.status == CardStatus.PIN_BLOCKED ? "Đã khóa" : c.pinTriesLeft + "/3 lần thử", c.pinTriesLeft < 3 ? R.color.sl_red : 0, false);
        Rows.add(rows, "PUK", c.pukTriesLeft + "/5 lần thử" + (c.pukUsed ? " · đã dùng" : ""));
        if (c.readerId != null) Rows.add(rows, "Hồ sơ bạn đọc", "Xem →", R.color.sl_green_text, false).setOnClickListener(v -> go(R.id.patronDetail, args("id", c.readerId)));
        Steps.section(p, "Lịch sử trên thẻ (" + c.history.size() + "/30)");
        LinearLayout hist = Steps.infoCard(p, 0);
        if (c.history.isEmpty()) Rows.add(hist, "Chưa có bản ghi", "");
        for (CardLogEntry e : c.history) {
            String amt = e.amount > 0 ? " · " + Fmt.money(e.amount) : "";
            Rows.add(hist, Fmt.counter(e.counter) + "  " + e.type.label, Fmt.time(e.time) + amt, 0, false)
                    .setOnClickListener(v -> go(R.id.txDetail, args("id", e.txId)));
        }
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; cardView = null; }
}
