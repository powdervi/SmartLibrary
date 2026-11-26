package com.smartlibrary.app.ui.admin.card;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.ItemEntityBinding;
import com.smartlibrary.app.model.CardStatus;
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
import com.smartlibrary.app.viewmodel.CardViewModel;

import java.util.Calendar;

/** Gia hạn thẻ (Flow 9) — yêu cầu PUK. */
public class RenewFragment extends WizardFragment {
    private static final int[] MONTHS = {12, 24, 48};
    private CardViewModel vm;
    private SmartCard card;
    private int months = 12;
    private PinPadView pad;

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        vm = new ViewModelProvider(this).get(CardViewModel.class);
        wz = new Wizard(b, "Gia hạn thẻ", new String[]{"Thời gian gia hạn", "Xác thực PUK", "Hoàn tất"}, v -> { if (wz.step() == 1) step(0); else back(); });
        busyOverlay(vm, "Đang ghi hạn sử dụng mới lên thẻ…", "Không rút thẻ khỏi đầu đọc");
        vm.card.observe(getViewLifecycleOwner(), r -> {
            if (r == null || !r.isOk()) return;
            boolean first = card == null;
            card = r.data;
            if (first) step(0);
        });
        vm.op().observe(getViewLifecycleOwner(), e -> {
            Result<LibraryTransaction> r = e.take();
            if (r == null) return;
            if (r.isOk() || Result.UNKNOWN_RESULT.equals(r.code)) {
                LinearLayout p = wz.show(2);
                done(p, r, "Đã gia hạn thẻ", "Hạn sử dụng mới: " + Fmt.date(r.data.dueAt));
                wz.closeIcon();
                wz.primary("Xong", true, v -> back());
            } else if (Result.WRONG_PUK.equals(r.code) || Result.INVALID.equals(r.code)) {
                pad.showError(r.message);
                if (r.triesLeft >= 0) pad.setHint("Còn " + r.triesLeft + "/5 lần thử PUK");
            } else if (Result.CARD_CANCELLED.equals(r.code)) {
                blocked(wz.show(1), r.message, card.id, false);
            } else error(r.message);
        });
        vm.get(arg("id"));
    }

    private long newExpiry(int m) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(Math.max(card.expiresAt, System.currentTimeMillis()));
        c.add(Calendar.MONTH, m);
        return c.getTimeInMillis();
    }

    private void step(int i) {
        LinearLayout p = wz.show(i);
        header(card);
        if (i == 0) {
            if (card.status != CardStatus.ACTIVE && card.status != CardStatus.EXPIRED) {
                Steps.note(p, "Thẻ ở trạng thái \"" + card.status.label + "\" không thể gia hạn.", Steps.Tone.RED);
                wz.primary("Đóng", true, v -> back());
                return;
            }
            LinearLayout rows = Steps.infoCard(p, 0);
            Rows.add(rows, "Hạn hiện tại", Fmt.date(card.expiresAt), card.status == CardStatus.EXPIRED ? R.color.sl_amber : 0, false);
            Rows.add(rows, "Hạn mới", Fmt.date(newExpiry(months)), R.color.sl_green_text, false);
            Steps.caption(p, "Thời gian gia hạn").setPadding(0, 24, 0, 0);
            for (int m : MONTHS) {
                ItemEntityBinding e = Steps.entity(p);
                Entity.text(e, (m / 12) + " năm", "đến " + Fmt.date(newExpiry(m)), false);
                Entity.selectable(e, m == months);
                e.getRoot().setOnClickListener(v -> { months = m; step(0); });
            }
            Steps.note(p, "Gia hạn không thay đổi số dư, nợ và lịch sử trên thẻ. Cần mã PUK của chủ thẻ.", Steps.Tone.GRAY);
            wz.primary("Tiếp tục", true, v -> step(1));
        } else {
            pad = Steps.pinPad(p, "Nhập mã PUK 8 chữ số", card.holderName, 8);
            pad.setHint("Còn " + card.pukTriesLeft + "/5 lần thử PUK · PUK demo: 12345678");
            pad.setListener(n -> wz.enablePrimary(n == 8));
            wz.primary("Gia hạn " + (months / 12) + " năm", false, v -> vm.renew(card.id, pad.value(), months));
        }
    }
}
