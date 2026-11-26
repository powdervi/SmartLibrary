package com.smartlibrary.app.ui.admin;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentWizardBinding;
import com.smartlibrary.app.databinding.ItemEntityBinding;
import com.smartlibrary.app.model.CardStatus;
import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.common.TxDetailFragment;
import com.smartlibrary.app.ui.components.Entity;
import com.smartlibrary.app.ui.components.PinPadView;
import com.smartlibrary.app.ui.components.Pills;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.Wizard;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.BaseViewModel;

import java.util.List;

/** Nền chung cho các wizard giao dịch thẻ của thủ thư. */
public abstract class WizardFragment extends BaseFragment {
    public interface OnPick<T> { void pick(T item); }

    protected FragmentWizardBinding b;
    protected Wizard wz;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentWizardBinding.inflate(i, c, false);
        return b.getRoot();
    }

    protected void busyOverlay(BaseViewModel vm, String title, String sub) {
        vm.busy().observe(getViewLifecycleOwner(), busy -> wz.processing(busy, title, sub));
    }

    protected void header(SmartCard c) {
        if (c == null) { wz.headerCard(null, null, null); return; }
        wz.headerCard(c.holderName, c.cardNo, "Số dư · Nợ\n" + Fmt.money(c.balance) + " · " + Fmt.money(c.debt));
    }

    /** Danh sách thẻ để chọn (bỏ thẻ trắng). */
    protected void cardList(LinearLayout p, List<SmartCard> cards, String selected, String connected, OnPick<SmartCard> pick) {
        for (SmartCard c : cards) {
            if (c.status == CardStatus.UNISSUED) continue;
            ItemEntityBinding e = Steps.entity(p);
            Entity.avatar(e, c.initials(), false);
            Entity.text(e, c.holderName, c.cardNo, true);
            if (c.id.equals(connected)) Entity.meta(e, "● Đang cắm trong đầu đọc", R.color.sl_green_text);
            else Entity.meta(e, "Đang mượn " + c.borrowedCopies.size() + " · nợ " + Fmt.money(c.debt), R.color.sl_text_muted);
            e.entPill.setVisibility(View.VISIBLE);
            Pills.card(e.entPill, c.status);
            Entity.selectable(e, c.id.equals(selected));
            e.entRadio.setVisibility(View.GONE);
            e.getRoot().setOnClickListener(v -> pick.pick(c));
        }
    }

    protected PinPadView pinStep(LinearLayout p, SmartCard c, String title) {
        PinPadView pad = Steps.pinPad(p, title, c.holderName, 6);
        pad.setHint("Còn " + c.pinTriesLeft + "/3 lần thử · PIN demo: 1234");
        pad.setListener(n -> wz.enablePrimary(n >= 4));
        Ui.slideIn(pad, 0);
        return pad;
    }

    /** true nếu PIN đúng; ngược lại hiển thị lỗi / trạng thái khóa. */
    protected boolean handlePin(Result<String> r, PinPadView pad, LinearLayout p, String cardId) {
        if (r.isOk()) return true;
        if (Result.PIN_BLOCKED.equals(r.code) || Result.CARD_STATE.equals(r.code)) {
            blocked(p, r.message, cardId, Result.PIN_BLOCKED.equals(r.code));
        } else {
            pad.showError(r.message);
            if (r.triesLeft >= 0) pad.setHint("Còn " + r.triesLeft + "/3 lần thử");
            wz.enablePrimary(false);
        }
        return false;
    }

    protected void blocked(LinearLayout p, String msg, String cardId, boolean canUnblock) {
        p.removeAllViews();
        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(0, Ui.dp(requireContext(), 20), 0, 0);
        ImageView ic = new ImageView(requireContext());
        ic.setImageResource(canUnblock ? R.drawable.ic_lock : R.drawable.ic_block);
        ic.setImageTintList(ColorStateList.valueOf(Ui.color(requireContext(), R.color.sl_red)));
        ic.setBackgroundResource(R.drawable.bg_circle);
        Ui.tint(ic, Ui.color(requireContext(), R.color.sl_red_soft));
        int pad = Ui.dp(requireContext(), 20);
        ic.setPadding(pad, pad, pad, pad);
        box.addView(ic, new LinearLayout.LayoutParams(Ui.dp(requireContext(), 80), Ui.dp(requireContext(), 80)));
        TextView t = Steps.section(box, canUnblock ? "PIN đã bị khóa" : "Không thể tiếp tục");
        t.setTextColor(Ui.color(requireContext(), R.color.sl_red_dark));
        t.setGravity(Gravity.CENTER);
        Steps.caption(box, msg + (canUnblock ? " Thẻ cần được mở khóa bằng mã PUK 8 chữ số. Nhập sai PUK 5 lần thẻ sẽ bị hủy." : ""))
                .setGravity(Gravity.CENTER);
        p.addView(box);
        Ui.pop(box, 0);
        if (canUnblock) {
            wz.primary("Mở khóa bằng PUK", true, v -> replace(R.id.puk, args("id", cardId)));
        } else {
            wz.primary("Đóng", true, v -> back());
        }
        wz.secondary("Về đầu đọc", v -> goReader());
    }

    protected void goReader() {
        try { nav().popBackStack(R.id.reader, false); } catch (Exception ignored) { }
        if (nav().getCurrentDestination() == null || nav().getCurrentDestination().getId() != R.id.reader) go(R.id.reader);
    }

    /** Bước thành công: dấu tích vẽ dần + biên lai điện tử. */
    protected void done(LinearLayout p, Result<LibraryTransaction> r, String title, String sub) {
        LibraryTransaction t = r.data;
        if (r.isOk()) {
            Steps.success(p, title, sub);
        } else {
            Steps.note(p, r.message + " Mở Trung tâm đối soát và dùng \"Kiểm tra lại\" để xác nhận kết quả.", Steps.Tone.AMBER)
                    .setOnClickListener(v -> go(R.id.recon));
        }
        if (t != null) {
            wz.headerCard(t.readerName, t.cardNo, "Số dư · Nợ\n" + Fmt.money(t.balanceAfter) + " · " + Fmt.money(t.debtAfter));
            LinearLayout rows = Steps.receipt(p, t.id, 550);
            TxDetailFragment.fillReceipt(rows, t, true);
        }
        device().refresh();
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); b = null; }
}
