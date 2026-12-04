package com.smartlibrary.app.ui.admin.card;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.smartlibrary.app.R;
import com.smartlibrary.app.demo.LibraryRules;
import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.ui.admin.WizardFragment;
import com.smartlibrary.app.ui.components.PinPadView;
import com.smartlibrary.app.ui.components.Wizard;
import com.smartlibrary.app.viewmodel.CardViewModel;

/** Đổi PIN (Flow 5): PIN hiện tại → PIN mới → xác nhận. */
public class ChangePinFragment extends WizardFragment {
    private CardViewModel vm;
    private SmartCard card;
    private String oldPin, newPin;
    private PinPadView pad;

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        if (com.smartlibrary.app.repository.RepositoryProvider.isRemoteCardSession()) {
            // Remote: đổi PIN là thao tác trên Card Session thật (REST M3-PIN-B1) — KHÔNG dùng MockCardRepository.
            replace(R.id.remoteChangePin, null);
            return;
        }
        vm = new ViewModelProvider(this).get(CardViewModel.class);
        wz = new Wizard(b, "Đổi PIN", new String[]{"PIN hiện tại", "PIN mới", "Xác nhận PIN mới"}, v -> back());
        busyOverlay(vm, "Đang ghi PIN mới lên thẻ…", "Không rút thẻ khỏi đầu đọc");
        vm.card.observe(getViewLifecycleOwner(), r -> {
            if (r == null || !r.isOk()) return;
            boolean first = card == null;
            card = r.data;
            if (first) step(0);
        });
        vm.pinResult().observe(getViewLifecycleOwner(), e -> {
            Result<String> r = e.take();
            if (r == null || wz.step() != 0) return;
            if (handlePin(r, pad, b.wzContent, card.id)) { oldPin = pad.value(); step(1); }
        });
        vm.op().observe(getViewLifecycleOwner(), e -> {
            Result<LibraryTransaction> r = e.take();
            if (r == null) return;
            if (r.isOk() || Result.UNKNOWN_RESULT.equals(r.code)) {
                oldPin = newPin = null;
                LinearLayout p = wz.show(2);
                done(p, r, "Đã đổi PIN", "PIN mới có hiệu lực ngay cho mọi giao dịch ghi.");
                wz.closeIcon();
                wz.primary("Xong", true, v -> back());
            } else {
                error(r.message);
                oldPin = newPin = null;
                if (Result.PIN_BLOCKED.equals(r.code)) blocked(wz.show(0), r.message, card.id, true);
                else step(0);
            }
        });
        vm.get(arg("id"));
    }

    private void step(int i) {
        LinearLayout p = wz.show(i);
        header(card);
        if (i == 0) {
            pad = pinStep(p, card, "Nhập PIN hiện tại");
            wz.primary("Tiếp tục", false, v -> vm.verifyPin(card.id, pad.value()));
        } else if (i == 1) {
            pad = pinStep(p, card, "Nhập PIN mới (4–6 chữ số)");
            pad.setHint("PIN mới phải khác PIN hiện tại");
            wz.primary("Tiếp tục", false, v -> {
                String val = pad.value();
                if (!LibraryRules.isValidPin(val)) { pad.showError("PIN gồm 4–6 chữ số"); return; }
                if (val.equals(oldPin)) { pad.showError("PIN mới phải khác PIN hiện tại"); return; }
                newPin = val;
                step(2);
            });
        } else {
            pad = pinStep(p, card, "Nhập lại PIN mới");
            pad.setHint("");
            wz.primary("Đổi PIN", false, v -> {
                if (!pad.value().equals(newPin)) { pad.showError("PIN nhập lại không khớp"); return; }
                vm.changePin(card.id, oldPin, newPin);
            });
        }
    }
}
