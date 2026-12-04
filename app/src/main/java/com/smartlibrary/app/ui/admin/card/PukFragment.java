package com.smartlibrary.app.ui.admin.card;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.smartlibrary.app.R;
import com.smartlibrary.app.demo.LibraryRules;
import com.smartlibrary.app.model.CardStatus;
import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.ui.admin.WizardFragment;
import com.smartlibrary.app.ui.components.PinPadView;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.Wizard;
import com.smartlibrary.app.viewmodel.CardViewModel;

/** Mở khóa PIN bằng PUK (Flow 6). Sai PUK 5 lần → thẻ bị hủy. */
public class PukFragment extends WizardFragment {
    private CardViewModel vm;
    private SmartCard card;
    private String puk, newPin;
    private PinPadView pad;

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        if (com.smartlibrary.app.repository.RepositoryProvider.isRemoteCardSession()) {
            // Remote: UNBLOCK là lệnh trên Card Session thật (REST M3) — KHÔNG dùng MockCardRepository / VERIFY_PUK giả lập.
            replace(R.id.remoteUnblock, null);
            return;
        }
        vm = new ViewModelProvider(this).get(CardViewModel.class);
        wz = new Wizard(b, "Mở khóa PIN bằng PUK", new String[]{"Nhập PUK", "PIN mới", "Xác nhận PIN mới"}, v -> back());
        busyOverlay(vm, "Đang ghi PIN mới lên thẻ…", "Không rút thẻ khỏi đầu đọc");
        vm.card.observe(getViewLifecycleOwner(), r -> {
            if (r == null || !r.isOk()) return;
            boolean first = card == null;
            card = r.data;
            if (first) step(0);
        });
        vm.pukResult().observe(getViewLifecycleOwner(), e -> {
            Result<Boolean> r = e.take();
            if (r == null) return;
            if (r.isOk()) { puk = pad.value(); step(1); }
            else if (Result.CARD_CANCELLED.equals(r.code)) cancelled(r.message);
            else { pad.showError(r.message); if (r.triesLeft >= 0) pad.setHint("Còn " + r.triesLeft + "/5 lần thử PUK"); }
        });
        vm.op().observe(getViewLifecycleOwner(), e -> {
            Result<LibraryTransaction> r = e.take();
            if (r == null) return;
            if (r.isOk() || Result.UNKNOWN_RESULT.equals(r.code)) {
                puk = newPin = null;
                LinearLayout p = wz.show(2);
                header(card);
                done(p, r, "Đã mở khóa thẻ", "PIN mới đã được ghi lên thẻ. Số lần thử PIN đặt lại 3/3, bộ đếm PUK đặt lại 5/5.");
                wz.closeIcon();
                wz.primary("Xong", true, v -> back());
            } else if (Result.CARD_CANCELLED.equals(r.code)) cancelled(r.message);
            else { error(r.message); step(0); }
        });
        vm.get(arg("id"));
    }

    private void cancelled(String msg) {
        LinearLayout p = wz.show(0);
        header(card);
        blocked(p, msg + " Thẻ " + card.cardNo + " không thể mượn/trả. Cần phát hành thẻ mới cho bạn đọc.", card.id, false);
        wz.primary("Đóng", true, v -> back());
    }

    private void step(int i) {
        LinearLayout p = wz.show(i);
        header(card);
        if (i == 0) {
            if (card.status != CardStatus.PIN_BLOCKED) {
                Steps.note(p, card.status == CardStatus.CANCELLED ? "Thẻ đã bị hủy." : "Thẻ không ở trạng thái khóa PIN — không cần mở khóa.", Steps.Tone.GRAY);
                wz.primary("Đóng", true, v -> back());
                return;
            }
            pad = Steps.pinPad(p, "Nhập mã PUK 8 chữ số in trên phiếu niêm phong", card.holderName, 8);
            pad.setHint("Còn " + card.pukTriesLeft + "/5 lần thử PUK · PUK demo: 12345678");
            pad.setListener(n -> wz.enablePrimary(n == 8));
            wz.primary("Xác thực PUK", false, v -> vm.verifyPuk(card.id, pad.value()));
        } else if (i == 1) {
            pad = Steps.pinPad(p, "Chủ thẻ đặt PIN mới (4–6 chữ số)", card.holderName, 6);
            pad.setListener(n -> wz.enablePrimary(n >= 4));
            wz.primary("Tiếp tục", false, v -> {
                if (!LibraryRules.isValidPin(pad.value())) { pad.showError("PIN gồm 4–6 chữ số"); return; }
                newPin = pad.value();
                step(2);
            });
        } else {
            pad = Steps.pinPad(p, "Nhập lại PIN mới", card.holderName, 6);
            pad.setListener(n -> wz.enablePrimary(n >= 4));
            wz.primary("Mở khóa thẻ", false, v -> {
                if (!pad.value().equals(newPin)) { pad.showError("PIN nhập lại không khớp"); return; }
                vm.unblock(card.id, puk, newPin);
            });
        }
        if (i > 0) wz.secondary("Nhập lại", v -> step(1));
    }
}
