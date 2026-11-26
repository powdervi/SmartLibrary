package com.smartlibrary.app.ui.admin.loan;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.ItemEntityBinding;
import com.smartlibrary.app.demo.LibraryRules;
import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.model.Loan;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.ReturnQuote;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.ui.admin.WizardFragment;
import com.smartlibrary.app.ui.components.Entity;
import com.smartlibrary.app.ui.components.PinPadView;
import com.smartlibrary.app.ui.components.Rows;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.Wizard;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.CardViewModel;
import com.smartlibrary.app.viewmodel.LoanViewModel;

import java.util.List;

/** Wizard trả sách (Flow 4) — tính phạt quá hạn, trừ số dư trước, phần còn lại ghi nợ. */
public class ReturnFragment extends WizardFragment {
    private static final String[] STEPS = {"Chọn thẻ", "Chọn sách đang mượn", "Thông tin quá hạn", "Chi tiết phí phạt", "Nhập PIN", "Xác nhận trả sách", "Biên lai"};
    private CardViewModel cvm;
    private LoanViewModel lvm;
    private List<SmartCard> cards;
    private List<Loan> loans;
    private SmartCard card;
    private Loan loan;
    private ReturnQuote quote;
    private String token;
    private PinPadView pad;
    private String presetLoan;
    private boolean autoSkipped;

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        cvm = new ViewModelProvider(this).get(CardViewModel.class);
        lvm = new ViewModelProvider(this).get(LoanViewModel.class);
        wz = new Wizard(b, "Trả sách", STEPS, v -> onBack());
        busyOverlay(lvm, getString(R.string.processing_write), getString(R.string.processing_sub));
        String preset = arg("card") != null ? arg("card") : device().connectedCardId();
        presetLoan = arg("loan");
        cvm.cards.observe(getViewLifecycleOwner(), r -> {
            if (r == null || !r.isOk()) return;
            cards = r.data;
            for (SmartCard c : cards) if (c.id.equals(card == null ? preset : card.id)) card = c;
            if (wz.step() <= 0 && card != null && preset != null && !autoSkipped) { autoSkipped = true; step(1); }
            else if (wz.step() <= 0) step(0);
        });
        lvm.loans.observe(getViewLifecycleOwner(), r -> {
            if (r == null || !r.isOk()) return;
            loans = r.data;
            if (presetLoan != null) {
                for (Loan l : loans) if (l.id.equals(presetLoan)) loan = l;
                presetLoan = null;
                if (loan != null) { step(2); return; }
            }
            if (wz.step() == 1) step(1);
        });
        lvm.quote.observe(getViewLifecycleOwner(), r -> {
            if (r == null) return;
            if (!r.isOk()) { error(r.message); return; }
            quote = r.data;
            if (wz.step() == 2) step(2);
        });
        lvm.pinResult().observe(getViewLifecycleOwner(), e -> {
            Result<String> r = e.take();
            if (r == null || wz.step() != 4) return;
            if (handlePin(r, pad, b.wzContent, card.id)) { token = r.data; step(5); }
        });
        lvm.op().observe(getViewLifecycleOwner(), e -> {
            Result<LibraryTransaction> r = e.take();
            if (r == null) return;
            if (r.isOk() || Result.UNKNOWN_RESULT.equals(r.code)) {
                step(6);
                LibraryTransaction t = r.data;
                done(b.wzContent, r, "Trả sách thành công", t.fine > 0 ? "Phạt " + Fmt.money(t.fine) + " · trừ số dư " + Fmt.money(t.finePaidFromBalance) + " · ghi nợ " + Fmt.money(t.fineToDebt) : "Trả đúng hạn · không phát sinh phạt");
            } else if (Result.AUTH_REQUIRED.equals(r.code)) { error(r.message); step(4); }
            else error(r.message);
        });
        cvm.list(null, "all");
    }

    private void onBack() {
        int st = wz.step();
        if (st <= 0 || st == 6) back();
        else if (st == 5) { token = null; step(4); }
        else step(st - 1);
    }

    private void step(int i) {
        LinearLayout p = wz.show(i);
        header(i == 0 ? null : card);
        switch (i) {
            case 0:
                Steps.caption(p, "Chọn thẻ của bạn đọc trả sách");
                if (cards != null) cardList(p, cards, card == null ? null : card.id, device().connectedCardId(), c -> { card = c; loan = null; step(0); });
                wz.primary("Tiếp tục", card != null, v -> { loans = null; lvm.ofCard(card.id); step(1); });
                break;
            case 1:
                Steps.caption(p, "Sách " + card.holderName + " đang mượn");
                if (loans == null) { lvm.ofCard(card.id); Steps.caption(p, "Đang tải…"); }
                else {
                    long now = System.currentTimeMillis();
                    if (loans.isEmpty()) Steps.note(p, "Thẻ này không có sách đang mượn.", Steps.Tone.GRAY);
                    for (Loan l : loans) {
                        ItemEntityBinding e = Steps.entity(p);
                        Entity.cover(e, l.coverBg, l.coverFg, l.bookTitle);
                        Entity.text(e, l.bookTitle, l.copyId, true);
                        boolean od = l.isOverdue(now);
                        Entity.meta(e, od ? "Quá hạn " + LibraryRules.overdueDays(l.dueAt, now) + " ngày" : "Hạn " + Fmt.date(l.dueAt), od ? R.color.sl_red : R.color.sl_green_text);
                        Entity.selectable(e, loan != null && loan.id.equals(l.id));
                        e.getRoot().setOnClickListener(v -> { loan = l; step(1); });
                    }
                }
                wz.primary("Tiếp tục", loan != null, v -> { quote = null; lvm.quote(loan.id); step(2); });
                break;
            case 2: {
                if (quote == null || !quote.loan.id.equals(loan.id)) { lvm.quote(loan.id); wz.primary("Đang tính…", false, null); Steps.caption(p, "Đang tính thời gian quá hạn…"); break; }
                ItemEntityBinding e = Steps.entity(p);
                Entity.cover(e, loan.coverBg, loan.coverFg, loan.bookTitle);
                Entity.text(e, loan.bookTitle, loan.copyId, true);
                boolean od = quote.overdueDays > 0;
                TextView big = Steps.note(p, od ? "Quá hạn " + Fmt.duration(quote.overdueMillis) + "\nThời gian quá hạn được làm tròn lên theo ngày → " + quote.overdueDays + " ngày"
                        : "Trả đúng hạn\nKhông phát sinh phí phạt.", od ? Steps.Tone.RED : Steps.Tone.GREEN);
                big.setTextSize(14);
                Ui.pop(big, 0);
                LinearLayout rows = Steps.infoCard(p, 12);
                Rows.add(rows, "Ngày mượn", Fmt.date(loan.borrowedAt));
                Rows.add(rows, "Hạn trả", Fmt.date(loan.dueAt));
                Rows.add(rows, "Ngày trả", Fmt.time(quote.returnAt));
                Rows.add(rows, "Số ngày tính phạt", quote.overdueDays + " ngày", od ? R.color.sl_red : 0, false);
                wz.primary("Tiếp tục", true, v -> step(3));
                break;
            }
            case 3: {
                Steps.bigAmount(p, "Phí phạt quá hạn", Fmt.money(quote.fine), quote.fine > 0 ? R.color.sl_red : R.color.sl_green_text);
                Steps.caption(p, quote.overdueDays + " ngày × 2.000đ").setGravity(android.view.Gravity.CENTER);
                LinearLayout rows = Steps.infoCard(p, 4);
                Rows.add(rows, "Số dư hiện tại", Fmt.money(quote.balanceBefore));
                Rows.add(rows, "Trừ từ số dư", Fmt.money(quote.fromBalance));
                Rows.add(rows, "Ghi vào nợ", Fmt.money(quote.toDebt), quote.toDebt > 0 ? R.color.sl_red : 0, false);
                Rows.add(rows, "Số dư sau", Fmt.money(quote.balanceAfter), R.color.sl_green_text, false);
                Rows.add(rows, "Nợ sau", Fmt.money(quote.debtAfter), quote.debtAfter > 0 ? R.color.sl_red : 0, false);
                Steps.note(p, "Phí phạt trừ vào số dư trước; phần còn thiếu ghi vào nợ trên thẻ. Thanh toán nợ là một giao dịch riêng.", Steps.Tone.GRAY);
                if (quote.debtAfter > LibraryRules.DEBT_LIMIT) Steps.note(p, "Nợ sau giao dịch vượt 50.000đ — bạn đọc sẽ bị chặn quyền mượn mới.", Steps.Tone.AMBER);
                wz.primary("Tiếp tục", true, v -> step(4));
                break;
            }
            case 4:
                pad = pinStep(p, card, "Chủ thẻ nhập PIN để xác nhận trả sách");
                wz.primary("Xác thực PIN", false, v -> lvm.verifyPin(card.id, pad.value()));
                break;
            case 5: {
                ItemEntityBinding e = Steps.entity(p);
                Entity.cover(e, loan.coverBg, loan.coverFg, loan.bookTitle);
                Entity.text(e, loan.bookTitle, loan.copyId, true);
                LinearLayout rows = Steps.infoCard(p, 4);
                Rows.add(rows, "Bạn đọc", card.holderName);
                Rows.add(rows, "Quá hạn", quote.overdueDays + " ngày");
                Rows.add(rows, "Phí phạt", Fmt.money(quote.fine), quote.fine > 0 ? R.color.sl_red : 0, false);
                Rows.add(rows, "Số dư sau", Fmt.money(quote.balanceAfter));
                Rows.add(rows, "Nợ sau", Fmt.money(quote.debtAfter));
                Rows.mono(rows, "Bộ đếm thẻ", Fmt.counter(card.counter) + " → " + Fmt.counter(card.counter + 1));
                Steps.note(p, "PIN đã xác thực. Bản sao sẽ được đánh dấu đã trả, phí phạt được quyết toán trên thẻ.", Steps.Tone.ADMIN);
                wz.primary("Xác nhận trả sách", true, v -> lvm.returnBook(card.id, loan.id, token));
                break;
            }
            case 6:
                wz.closeIcon();
                wz.primary("Trả cuốn khác", true, v -> { loan = null; loans = null; quote = null; token = null; lvm.ofCard(card.id); step(1); });
                wz.secondary("Về tổng quan", v -> goHome());
                break;
        }
    }
}
