package com.smartlibrary.app.ui.components;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.smartlibrary.app.databinding.SheetPinBinding;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.repository.RepositoryProvider;
import com.smartlibrary.app.utils.Ui;

/**
 * Bottom sheet "chủ thẻ nhập PIN". Tự gọi Backend xác thực; PIN không rời khỏi sheet.
 * Kết quả trả về chủ màn hình qua Fragment Result API: token dùng một lần, hoặc trạng thái bị khóa.
 */
public class PinSheet extends BottomSheetDialogFragment {
    public static final String KEY = "pin_sheet";
    public static final String TOKEN = "token";
    public static final String BLOCKED = "blocked";

    public interface Listener {
        void onVerified(String token);

        default void onBlocked() {}
    }

    private SheetPinBinding b;
    private boolean busy;

    public static void show(Fragment host, String cardId, String title, String holder, Listener l) {
        host.getChildFragmentManager().setFragmentResultListener(KEY, host.getViewLifecycleOwner(), (k, res) -> {
            if (res.getBoolean(BLOCKED)) l.onBlocked();
            else l.onVerified(res.getString(TOKEN));
        });
        PinSheet s = new PinSheet();
        Bundle a = new Bundle();
        a.putString("card", cardId); a.putString("title", title); a.putString("holder", holder);
        s.setArguments(a);
        s.show(host.getChildFragmentManager(), KEY);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inf, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = SheetPinBinding.inflate(inf, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        Bundle a = requireArguments();
        b.pinTitle.setText(a.getString("title"));
        b.pinSub.setText(a.getString("holder") + " nhập PIN");
        b.pinPad.setMaxLength(6);
        b.pinPad.setHint("PIN 4–6 chữ số · Demo: 1234");
        b.pinPad.setListener(n -> b.pinVerify.setEnabled(n >= 4 && !busy));
        b.pinVerify.setEnabled(false);
        b.pinVerify.setOnClickListener(v -> verify(a.getString("card")));
        b.pinUnblock.setOnClickListener(v -> { send(null, true); dismiss(); });
    }

    private void verify(String cardId) {
        busy = true;
        b.pinVerify.setEnabled(false);
        b.pinVerify.setText("Đang xác thực…");
        String pin = b.pinPad.value();
        RepositoryProvider.cards().verifyPin(cardId, pin, r -> {
            if (b == null) return;
            busy = false;
            b.pinVerify.setText("Xác thực");
            if (r.isOk()) {
                send(r.data, false);
                dismiss();
            } else if (Result.PIN_BLOCKED.equals(r.code) || Result.CARD_STATE.equals(r.code)) {
                Ui.show(b.pinPadBox, false);
                Ui.show(b.pinBlockedBox, true);
                b.pinBlockedMsg.setText(r.message);
                Ui.pop(b.pinBlockedBox, 0);
                Ui.show(b.pinUnblock, Result.PIN_BLOCKED.equals(r.code));
            } else {
                b.pinPad.showError(r.message);
                if (r.triesLeft >= 0) b.pinPad.setHint("Còn " + r.triesLeft + "/3 lần thử");
            }
        });
    }

    private void send(String token, boolean blocked) {
        Bundle res = new Bundle();
        res.putString(TOKEN, token);
        res.putBoolean(BLOCKED, blocked);
        getParentFragmentManager().setFragmentResult(KEY, res);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }
}
