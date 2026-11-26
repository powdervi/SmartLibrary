package com.smartlibrary.app.ui.admin.wallet;

import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputLayout;
import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.ItemEntityBinding;
import com.smartlibrary.app.demo.LibraryRules;
import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.ui.admin.WizardFragment;
import com.smartlibrary.app.ui.components.CardPicker;
import com.smartlibrary.app.ui.components.Entity;
import com.smartlibrary.app.ui.components.Forms;
import com.smartlibrary.app.ui.components.PinPadView;
import com.smartlibrary.app.ui.components.Rows;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.Wizard;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.CardViewModel;
import com.smartlibrary.app.viewmodel.WalletViewModel;

/** Nạp tiền (Flow 7) và Thanh toán phạt (Flow 8) — hai giao dịch tách biệt, đều cần PIN. */
public class FinanceFragment extends WizardFragment {
    private CardViewModel cvm;
    private WalletViewModel wvm;
    private SmartCard card;
    private boolean topUp = true;
    private long amount;
    private PinPadView pad;
    private TextView errBox, amountView;
    private LinearLayout rows;
    private TextInputLayout custom;

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        topUp = !"fine".equals(arg("mode"));
        cvm = new ViewModelProvider(this).get(CardViewModel.class);
        wvm = new ViewModelProvider(this).get(WalletViewModel.class);
        wz = new Wizard(b, "Nạp tiền / Thanh toán phạt", new String[]{"Nhập số tiền", "Nhập PIN", "Biên lai"}, v -> {
            if (wz.step() == 1) step(0); else back();
        });
        busyOverlay(wvm, getString(R.string.processing_write), getString(R.string.processing_sub));
        cvm.card.observe(getViewLifecycleOwner(), r -> {
            if (r == null || !r.isOk()) return;
            card = r.data;
            if (wz.step() <= 0) { amount = defaultAmount(); step(0); }
        });
        wvm.pinResult().observe(getViewLifecycleOwner(), e -> {
            Result<String> r = e.take();
            if (r == null || wz.step() != 1) return;
            if (handlePin(r, pad, b.wzContent, card.id)) {
                if (topUp) wvm.topUp(card.id, amount, r.data); else wvm.payFine(card.id, amount, r.data);
            }
        });
        wvm.op().observe(getViewLifecycleOwner(), e -> {
            Result<LibraryTransaction> r = e.take();
            if (r == null) return;
            if (r.isOk() || Result.UNKNOWN_RESULT.equals(r.code)) success(r);
            else { error(r.message); step(0); }
        });
        String preset = arg("card") != null ? arg("card") : device().connectedCardId();
        if (preset != null) cvm.get(preset); else step(0);
    }

    private long defaultAmount() {
        if (topUp) return 200_000;
        return card == null ? 0 : Math.min(card.debt, card.balance);
    }

    private void step(int i) {
        LinearLayout p = wz.show(i);
        header(card);
        if (i == 0) amountStep(p);
        else if (i == 1) {
            pad = pinStep(p, card, "Chủ thẻ nhập PIN để xác nhận " + (topUp ? "nạp " : "thanh toán ") + Fmt.money(amount));
            wz.primary("Xác thực PIN", false, v -> wvm.verifyPin(card.id, pad.value()));
        }
    }

    private void amountStep(LinearLayout p) {
        LinearLayout tabs = new LinearLayout(requireContext());
        tabs.setBackgroundResource(R.drawable.bg_segmented);
        int pd = Ui.dp(requireContext(), 4);
        tabs.setPadding(pd, pd, pd, pd);
        p.addView(tabs);
        tab(tabs, "Nạp tiền", topUp, () -> { topUp = true; amount = defaultAmount(); step(0); });
        tab(tabs, "Thanh toán phạt", !topUp, () -> { topUp = false; amount = defaultAmount(); step(0); });
        Steps.gap(p, 12);
        if (card == null) {
            ItemEntityBinding e = Steps.entity(p);
            e.entCardMini.setVisibility(View.VISIBLE);
            Entity.text(e, "Chọn thẻ", "Chưa có thẻ trong đầu đọc", false);
            e.entChevron.setVisibility(View.VISIBLE);
            e.getRoot().setOnClickListener(v -> CardPicker.show(requireContext(), "Chọn thẻ ảo", false, c -> cvm.get(c.id)));
            wz.primary("Tiếp tục", false, null);
            return;
        }
        TextView change = Steps.caption(p, "Đổi thẻ ›");
        change.setGravity(Gravity.END);
        change.setTextColor(Ui.color(requireContext(), R.color.sl_green_text));
        change.setOnClickListener(v -> CardPicker.show(requireContext(), "Chọn thẻ ảo", false, c -> cvm.get(c.id)));
        amountView = Steps.bigAmount(p, topUp ? "Số tiền nạp" : "Số tiền thanh toán phạt", Fmt.money(amount), R.color.sl_navy);
        GridLayout chips = new GridLayout(requireContext());
        chips.setColumnCount(2);
        p.addView(chips);
        if (topUp) {
            long[] v = {50_000, 100_000, 200_000, 500_000};
            for (long x : v) chip(chips, Fmt.money(x), "Số dư sau " + Fmt.money(card.balance + x), x);
        } else {
            chip(chips, "Toàn bộ nợ", Fmt.money(card.debt), card.debt);
            chip(chips, "50% nợ", Fmt.money(card.debt / 2), card.debt / 2);
            chip(chips, "10.000đ", "Trả một phần", 10_000);
            chip(chips, "Theo số dư", Fmt.money(Math.min(card.balance, card.debt)), Math.min(card.balance, card.debt));
        }
        custom = Forms.field(p, "Số tiền khác (đ)", "", InputType.TYPE_CLASS_NUMBER);
        custom.getEditText().addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence x, int a, int c, int d) { }
            @Override public void onTextChanged(CharSequence x, int a, int c, int d) { }
            @Override public void afterTextChanged(Editable e) { if (e.length() > 0) setAmount(Fmt.parseAmount(e.toString()), false); }
        });
        errBox = Steps.note(p, "", Steps.Tone.RED);
        errBox.setVisibility(View.GONE);
        rows = Steps.infoCard(p, 12);
        Steps.note(p, topUp ? "Nạp tiền KHÔNG tự động trừ nợ phạt. Thanh toán phạt là một giao dịch riêng. Số dư tối đa 5.000.000đ."
                : "Thanh toán phạt trừ vào số dư trên thẻ. Không được vượt quá số dư hoặc số nợ hiện có.", Steps.Tone.GRAY);
        refresh();
        wz.primary(topUp ? "Nạp " + Fmt.money(amount) : "Thanh toán " + Fmt.money(amount), true, v -> {
            String err = validate();
            if (err != null) { errBox.setText(err); errBox.setVisibility(View.VISIBLE); Ui.shake(errBox); return; }
            step(1);
        });
    }

    private void tab(LinearLayout tabs, String label, boolean on, Runnable click) {
        TextView t = new TextView(requireContext());
        t.setText(label);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(13);
        t.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        t.setBackgroundResource(R.drawable.bg_segment_on);
        t.setSelected(on);
        t.setTextColor(Ui.color(requireContext(), on ? R.color.sl_admin : R.color.sl_text_muted));
        t.setOnClickListener(v -> { if (!on) click.run(); });
        tabs.addView(t, new LinearLayout.LayoutParams(0, Ui.dp(requireContext(), 38), 1));
    }

    private void chip(GridLayout g, String label, String sub, long value) {
        MaterialButton btn = (MaterialButton) getLayoutInflater().inflate(R.layout.btn_outline, g, false);
        btn.setText(label + "\n" + sub);
        btn.setTextSize(13);
        btn.setStrokeColor(android.content.res.ColorStateList.valueOf(Ui.color(requireContext(), value == amount ? R.color.sl_admin : R.color.sl_border)));
        btn.setTextColor(Ui.color(requireContext(), R.color.sl_navy));
        btn.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Ui.color(requireContext(), value == amount ? R.color.sl_admin_soft : R.color.sl_white)));
        btn.setOnClickListener(v -> setAmount(value, true));
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED, 1f), GridLayout.spec(GridLayout.UNDEFINED, 1f));
        lp.width = 0;
        lp.setMargins(Ui.dp(requireContext(), 4), Ui.dp(requireContext(), 4), Ui.dp(requireContext(), 4), Ui.dp(requireContext(), 4));
        g.addView(btn, lp);
    }

    private void setAmount(long v, boolean rebuild) {
        long from = amount;
        amount = v;
        if (rebuild) { step(0); return; }
        Ui.countMoney(amountView, from, v);
        refresh();
        wz.primary(topUp ? "Nạp " + Fmt.money(amount) : "Thanh toán " + Fmt.money(amount), true, x -> {
            String err = validate();
            if (err != null) { errBox.setText(err); errBox.setVisibility(View.VISIBLE); Ui.shake(errBox); return; }
            step(1);
        });
    }

    private String validate() {
        return topUp ? LibraryRules.validateTopUp(card.balance, amount) : LibraryRules.validateFinePayment(card.balance, card.debt, amount);
    }

    private void refresh() {
        rows.removeAllViews();
        long bal = topUp ? card.balance + amount : card.balance - amount;
        long debt = topUp ? card.debt : card.debt - amount;
        Rows.add(rows, "Số dư hiện tại", Fmt.money(card.balance));
        Rows.add(rows, "Số dư sau giao dịch", Fmt.money(bal), R.color.sl_green_text, false);
        Rows.add(rows, "Nợ phạt hiện tại", Fmt.money(card.debt), card.debt > 0 ? R.color.sl_red : 0, false);
        Rows.add(rows, "Nợ phạt sau giao dịch", Fmt.money(debt));
        String err = validate();
        errBox.setVisibility(err == null ? View.GONE : View.VISIBLE);
        if (err != null) errBox.setText(err);
    }

    private void success(Result<LibraryTransaction> r) {
        LinearLayout p = wz.show(2);
        LibraryTransaction t = r.data;
        wz.headerCard(t.readerName, t.cardNo, "Số dư · Nợ\n" + Fmt.money(t.balanceAfter) + " · " + Fmt.money(t.debtAfter));
        if (r.isOk()) Steps.success(p, topUp ? "Nạp tiền thành công" : "Đã thanh toán phạt", null);
        else Steps.note(p, r.message, Steps.Tone.AMBER).setOnClickListener(v -> go(R.id.recon));
        // Balance change animation: số chạy từ giá trị cũ tới giá trị mới
        TextView big = Steps.bigAmount(p, topUp ? "Số dư mới" : "Nợ phạt còn lại", "", topUp ? R.color.sl_green_text : R.color.sl_red);
        Ui.countMoney(big, topUp ? t.balanceBefore : t.debtBefore, topUp ? t.balanceAfter : t.debtAfter);
        Steps.caption(p, "Từ " + Fmt.money(topUp ? t.balanceBefore : t.debtBefore)).setGravity(Gravity.CENTER);
        LinearLayout rc = Steps.receipt(p, t.id, 500);
        com.smartlibrary.app.ui.common.TxDetailFragment.fillReceipt(rc, t, true);
        device().refresh();
        wz.closeIcon();
        wz.primary("Giao dịch khác", true, v -> { cvm.get(card.id); amount = defaultAmount(); });
        wz.secondary("Xong", v -> back());
    }
}
