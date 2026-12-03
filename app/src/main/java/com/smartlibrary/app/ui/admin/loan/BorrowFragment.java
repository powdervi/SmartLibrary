package com.smartlibrary.app.ui.admin.loan;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.ItemEntityBinding;
import com.smartlibrary.app.demo.LibraryRules;
import com.smartlibrary.app.model.BookCopy;
import com.smartlibrary.app.model.CopyStatus;
import com.smartlibrary.app.model.Eligibility;
import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.ui.admin.WizardFragment;
import com.smartlibrary.app.ui.components.Entity;
import com.smartlibrary.app.ui.components.PinPadView;
import com.smartlibrary.app.ui.components.Rows;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.Wizard;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.BookViewModel;
import com.smartlibrary.app.viewmodel.CardViewModel;
import com.smartlibrary.app.viewmodel.LoanViewModel;

import java.util.List;

/** Wizard mượn sách (Flow 3): thẻ → bản sao → điều kiện → PIN → xác nhận → biên lai. */
public class BorrowFragment extends WizardFragment {
    private static final String[] STEPS = {"Chọn thẻ", "Chọn bản sao", "Kiểm tra điều kiện", "Nhập PIN", "Xác nhận", "Biên lai"};
    private CardViewModel cvm;
    private LoanViewModel lvm;
    private BookViewModel bvm;
    private List<SmartCard> cards;
    private List<BookCopy> copies;
    private SmartCard card;
    private BookCopy copy;
    private String token;
    private PinPadView pad;
    private LinearLayout copyList;
    private boolean autoSkipped;

    @Override protected boolean topLevel() { return true; }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        cvm = new ViewModelProvider(this).get(CardViewModel.class);
        lvm = new ViewModelProvider(this).get(LoanViewModel.class);
        bvm = new ViewModelProvider(this).get(BookViewModel.class);
        wz = new Wizard(b, "Mượn sách", STEPS, v -> onBack());
        busyOverlay(lvm, getString(R.string.processing_write), getString(R.string.processing_sub));
        String preset = arg("card") != null ? arg("card") : device().connectedCardId();
        cvm.cards.observe(getViewLifecycleOwner(), r -> {
            if (r == null || !r.isOk()) return;
            cards = r.data;
            for (SmartCard c : cards) if (c.id.equals(card == null ? preset : card.id)) card = c;
            if (wz.step() <= 0 && card != null && preset != null && !autoSkipped) { autoSkipped = true; step(1); }
            else if (wz.step() <= 0) step(0);
        });
        bvm.copies.observe(getViewLifecycleOwner(), r -> { if (r != null && r.isOk()) { copies = r.data; if (wz.step() == 1) renderCopies(); } });
        lvm.eligibility.observe(getViewLifecycleOwner(), r -> { if (r != null && wz.step() == 2) renderChecks(r); });
        lvm.pinResult().observe(getViewLifecycleOwner(), e -> {
            Result<String> r = e.take();
            if (r == null || wz.step() != 3) return;
            if (handlePin(r, pad, b.wzContent, card.id)) { token = r.data; step(4); }
        });
        lvm.op().observe(getViewLifecycleOwner(), e -> {
            Result<LibraryTransaction> r = e.take();
            if (r == null) return;
            if (r.isOk() || Result.UNKNOWN_RESULT.equals(r.code)) { step(5); done(b.wzContent, r, "Mượn sách thành công", "Hạn trả " + Fmt.date(r.data.dueAt)); }
            else if (Result.AUTH_REQUIRED.equals(r.code)) { error(r.message); step(3); }
            else error(r.message);
        });
        cvm.list(null, "all");
        bvm.borrowable(null);
    }

    private void onBack() {
        int st = wz.step();
        if (st <= 0 || st == 5) back();
        else if (st == 4) { token = null; step(3); }
        else step(st - 1);
    }

    private void step(int i) {
        LinearLayout p = wz.show(i);
        header(i == 0 ? null : card);
        switch (i) {
            case 0:
                Steps.caption(p, "Chọn thẻ đang cắm trong đầu đọc ảo hoặc thẻ của bạn đọc");
                if (cards != null) cardList(p, cards, card == null ? null : card.id, device().connectedCardId(), c -> { card = c; step(0); });
                wz.primary("Tiếp tục", card != null, v -> step(1));
                break;
            case 1: {
                EditText search = (EditText) getLayoutInflater().inflate(R.layout.view_search_field, p, false);
                search.setHint("Quét hoặc nhập mã bản sao / tên sách");
                p.addView(search);
                Steps.gap(p, 10);
                copyList = new LinearLayout(requireContext());
                copyList.setOrientation(LinearLayout.VERTICAL);
                p.addView(copyList);
                search.addTextChangedListener(new TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence x, int a, int c, int d) { }
                    @Override public void onTextChanged(CharSequence x, int a, int c, int d) { }
                    @Override public void afterTextChanged(Editable ed) { bvm.borrowable(ed.toString()); }
                });
                renderCopies();
                wz.primary("Tiếp tục", copy != null, v -> step(2));
                break;
            }
            case 2:
                Steps.caption(p, "Backend kiểm tra điều kiện mượn của thẻ " + card.cardNo);
                Steps.note(p, "Kiểm tra theo dữ liệu Backend/MySQL. Thẻ xác nhận lại số dư, nợ và counter sau khi xác thực PIN.", Steps.Tone.BLUE);
                wz.primary("Đang kiểm tra…", false, null);
                lvm.checkEligibility(card.id);
                break;
            case 3:
                pad = pinStep(p, card, "Chủ thẻ nhập PIN (4–6 số)");
                wz.primary("Xác thực PIN", false, v -> lvm.verifyPin(card.id, pad.value()));
                break;
            case 4: {
                ItemEntityBinding head = Steps.entity(p);
                Entity.cover(head, copy.coverBg, copy.coverFg, copy.bookTitle);
                Entity.text(head, copy.bookTitle, copy.bookAuthor, false);
                Entity.meta(head, copy.id, R.color.sl_text_muted);
                LinearLayout rows = Steps.infoCard(p, 4);
                long now = System.currentTimeMillis();
                Rows.add(rows, "Bạn đọc", card.holderName);
                Rows.mono(rows, "Thẻ", card.cardNo);
                Rows.add(rows, "Ngày mượn", Fmt.date(now));
                Rows.add(rows, "Hạn trả (14 ngày)", Fmt.date(now + LibraryRules.LOAN_DAYS * LibraryRules.DAY), R.color.sl_green_text, false);
                Rows.add(rows, "Vị trí", copy.shelf);
                Rows.mono(rows, "Bộ đếm thẻ", Fmt.counter(card.counter) + " → " + Fmt.counter(card.counter + 1));
                Steps.note(p, "PIN đã xác thực. Giao dịch sẽ được ghi lên thẻ và nhật ký, tăng bộ đếm lên " + Fmt.counter(card.counter + 1) + ".", Steps.Tone.ADMIN);
                wz.primary("Xác nhận mượn", true, v -> lvm.borrow(card.id, copy.id, token));
                break;
            }
            case 5:
                wz.closeIcon();
                wz.primary("Mượn cuốn khác", true, v -> { copy = null; token = null; cvm.list(null, "all"); bvm.borrowable(null); step(1); });
                wz.secondary("Về tổng quan", v -> goHome());
                break;
        }
    }

    private void renderCopies() {
        if (copyList == null || copies == null) return;
        copyList.removeAllViews();
        int n = 0;
        for (BookCopy c : copies) {
            if (n++ > 40) break;
            ItemEntityBinding e = Steps.entity(copyList);
            Entity.cover(e, c.coverBg, c.coverFg, c.bookTitle);
            Entity.text(e, c.bookTitle, c.id, true);
            boolean av = c.status == CopyStatus.AVAILABLE;
            Entity.meta(e, av ? c.shelf : c.status.label, av ? R.color.sl_green_text : R.color.sl_red);
            Entity.selectable(e, copy != null && copy.id.equals(c.id));
            if (!av) { e.getRoot().setAlpha(0.45f); continue; }
            e.getRoot().setOnClickListener(v -> { copy = c; renderCopies(); wz.enablePrimary(true); });
        }
        if (copies.isEmpty()) Steps.caption(copyList, "Không tìm thấy bản sao phù hợp.");
    }

    /** Các mục kiểm tra lần lượt hiện ra (300ms/mục), sau đó là kết luận. */
    private void renderChecks(Result<Eligibility> r) {
        LinearLayout p = b.wzContent;
        if (!r.isOk()) { Steps.note(p, r.message, Steps.Tone.RED); return; }
        Eligibility el = r.data;
        for (int i = 0; i < el.checks.size(); i++) {
            Eligibility.Check c = el.checks.get(i);
            View row = Steps.check(p, c.label, c.value, c.passed).getRoot();
            row.setAlpha(0f);
            row.setTranslationY(Ui.dp(requireContext(), 6));
            row.animate().alpha(1f).translationY(0).setStartDelay(300L * (i + 1)).setDuration(250).start();
        }
        p.postDelayed(() -> {
            if (b == null || wz.step() != 2) return;
            boolean ok = el.eligible();
            Steps.Tone tone = ok ? Steps.Tone.GREEN : Steps.Tone.RED;
            View banner = Steps.note(p, ok ? "Đủ điều kiện mượn\nTiếp tục để chủ thẻ xác thực PIN." : "Không đủ điều kiện mượn\n" + el.firstFailure(), tone);
            Ui.pop(banner, 0);
            if (ok) wz.primary("Tiếp tục", true, v -> step(3));
            else wz.primary("Chọn thẻ khác", true, v -> { card = null; step(0); });
        }, 300L * (el.checks.size() + 1));
    }
}
