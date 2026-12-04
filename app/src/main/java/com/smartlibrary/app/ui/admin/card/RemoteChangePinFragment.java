package com.smartlibrary.app.ui.admin.card;

import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.textfield.TextInputLayout;
import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentScrollBinding;
import com.smartlibrary.app.model.PinChange;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.Forms;
import com.smartlibrary.app.ui.components.Rows;
import com.smartlibrary.app.ui.components.SecureScreen;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.ChangePinFlow;
import com.smartlibrary.app.viewmodel.ChangePinFlow.State;
import com.smartlibrary.app.viewmodel.ChangePinViewModel;

import java.util.Map;

/**
 * Đổi PIN THẺ (Java Card) qua Backend thật — M3-PIN-B1 {@code POST /card-sessions/{id}/change-pin}.
 * Luồng: ADMIN → Đầu đọc → cắm thẻ ACTIVE → "Đổi PIN thẻ". Không phải đổi mật khẩu đăng nhập ứng dụng.
 * PIN: ô số dạng mật khẩu, không lưu trạng thái ô, không autofill, FLAG_SECURE; đọc thành {@code char[]} và xoá ô ngay khi
 * xác nhận, khi rời màn hình. Không có PIN trong Bundle, trạng thái lưu của ViewModel, bộ nhớ bền hay log.
 */
public class RemoteChangePinFragment extends BaseFragment {
    private FragmentScrollBinding b;
    private ChangePinFlow flow;
    private LinearLayout header, status, form;
    private TextInputLayout fOld, fNew, fConfirm;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentScrollBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        TopBar.setup(b.bar, true, "Đổi PIN thẻ", R.drawable.ic_close, v -> back());
        SecureScreen.acquire(getActivity());
        ChangePinViewModel vm = new ViewModelProvider(this).get(ChangePinViewModel.class);
        flow = vm.flow(device());
        LinearLayout p = b.scrollContent;
        if (flow == null) {
            Steps.note(p, "Đổi PIN qua Backend chỉ có khi dùng Card Session thật (Remote).", Steps.Tone.AMBER);
            return;
        }
        Steps.note(p, "Đây là PIN của THẺ THƯ VIỆN (Java Card), dùng khi mượn/trả và đọc hồ sơ trên thẻ. "
                + "Không phải mật khẩu đăng nhập ứng dụng.", Steps.Tone.BLUE);
        header = Steps.infoCard(p, 12);
        status = new LinearLayout(requireContext());
        status.setOrientation(LinearLayout.VERTICAL);
        p.addView(status);
        form = new LinearLayout(requireContext());
        form.setOrientation(LinearLayout.VERTICAL);
        p.addView(form);
        Steps.section(form, "Sinh viên tự nhập PIN");
        fOld = pinField(form, "PIN hiện tại (4–6 chữ số)");
        fNew = pinField(form, "PIN mới (4–6 chữ số, khác PIN hiện tại)");
        fConfirm = pinField(form, "Nhập lại PIN mới");
        Steps.caption(form, "Backend tự xác thực PIN hiện tại rồi đổi PIN trong cùng một thao tác. PIN hiện tại sai sẽ trừ một lượt thử.");
        Ui.show(b.scrollFooter, true);
        b.scrollPrimary.setOnClickListener(v -> onPrimary());
        b.scrollSecondary.setVisibility(View.GONE);
        vm.ticks().observe(getViewLifecycleOwner(), t -> render());
        device().remoteSession().observe(getViewLifecycleOwner(), l -> { flow.sync(); render(); });
    }

    private TextInputLayout pinField(ViewGroup parent, String label) {
        TextInputLayout t = Forms.field(parent, label, "", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        t.setEndIconMode(TextInputLayout.END_ICON_PASSWORD_TOGGLE);
        EditText e = t.getEditText();
        if (e != null) {
            e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
            e.setSaveEnabled(false);
            e.setLongClickable(false); // không sao chép/dán PIN
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        }
        return t;
    }

    private void onPrimary() {
        if (!flow.canSubmit()) {
            if (!flow.isBusy()) back(); // kết thúc / không đủ điều kiện → về Đầu đọc
            return;                     // đang kiểm/gửi: bỏ qua lần bấm thêm (double tap)
        }
        char[] o = chars(fOld), n = chars(fNew), c = chars(fConfirm);
        boolean started = flow.submit(o, n, c); // flow ghi đè o, n, c
        // Lỗi định dạng ở ô → giữ để sửa; mọi trường hợp khác (đã gửi kiểm phiên, phiên mất…) → xoá PIN khỏi ô.
        if (started || flow.fieldErrors().isEmpty()) clearPins();
        else Ui.shake(b.scrollContent);
    }

    private static char[] chars(TextInputLayout t) {
        Editable e = t.getEditText() == null ? null : t.getEditText().getText();
        if (e == null) return new char[0];
        char[] out = new char[e.length()];
        e.getChars(0, e.length(), out, 0);
        return out;
    }

    private void clearPins() {
        for (TextInputLayout t : new TextInputLayout[]{fOld, fNew, fConfirm}) {
            if (t != null && t.getEditText() != null && t.getEditText().getText() != null) t.getEditText().getText().clear();
        }
    }

    private void render() {
        if (b == null || flow == null) return;
        State st = flow.state();
        header.removeAllViews();
        ChangePinFlow.Target t = flow.target();
        if (t != null) {
            Rows.mono(header, "CardUID", t.cardUid);
            Rows.add(header, "Thẻ trong hệ thống (CardID)", "#" + t.cardId);
            Rows.add(header, "Đầu đọc", t.readerName == null ? "—" : t.readerName);
        }
        if (flow.triesLeft() >= 0 && st != State.SUCCEEDED) {
            Rows.add(header, "Lần thử PIN còn lại", flow.triesLeft() + "/3");
        }
        status.removeAllViews();
        boolean editable = flow.canSubmit() || st == State.CHECKING || st == State.SENDING;
        Ui.show(form, editable);
        for (TextInputLayout f : new TextInputLayout[]{fOld, fNew, fConfirm}) f.setEnabled(flow.canSubmit());
        Map<String, String> fe = flow.fieldErrors();
        fOld.setError(fe.get(ChangePinFlow.F_OLD));
        fNew.setError(fe.get(ChangePinFlow.F_NEW));
        fConfirm.setError(fe.get(ChangePinFlow.F_CONFIRM));
        b.scrollPrimary.setEnabled(!flow.isBusy());
        String m = flow.message();
        switch (st) {
            case EDITING:
                b.scrollPrimary.setText("Xác nhận đổi PIN");
                break;
            case CHECKING:
                Steps.note(status, "Đang kiểm tra phiên và CardID trước khi đổi PIN…", Steps.Tone.BLUE);
                b.scrollPrimary.setText("Đang kiểm tra…");
                break;
            case SENDING:
                Steps.note(status, "Đang đổi PIN trên thẻ… Không rút thẻ khỏi đầu đọc.", Steps.Tone.BLUE);
                b.scrollPrimary.setText("Đang đổi PIN…");
                break;
            case WRONG_PIN: case REJECTED:
                if (m != null) Steps.note(status, m, Steps.Tone.RED);
                b.scrollPrimary.setText("Xác nhận đổi PIN");
                break;
            case SUCCEEDED: {
                clearPins();
                PinChange r = flow.result();
                Steps.success(status, "Đổi PIN thành công", "PIN mới có hiệu lực ngay. Dùng PIN mới cho lần xác thực tiếp theo.");
                LinearLayout card = Steps.infoCard(status, 12);
                if (r != null) {
                    Rows.mono(card, "CardUID", r.cardUid);
                    Rows.add(card, "CardID", r.cardId == null ? "—" : "#" + r.cardId);
                    Rows.add(card, "Trạng thái thẻ", r.appletState == null ? "Chưa đọc lại được (PIN vẫn đã đổi)" : r.appletState);
                    if (r.pinTriesLeft >= 0) Rows.add(card, "Lần thử PIN còn lại", r.pinTriesLeft + "/3");
                }
                if (r != null && r.pinVerified) {
                    Steps.caption(status, "Phiên hiện tại đã xác thực bằng PIN mới: ở màn Đầu đọc có thể bấm \"Đọc lại hồ sơ\" (GET_INFO) mà không nhập PIN lại.");
                }
                b.scrollPrimary.setText("Về Đầu đọc");
                break;
            }
            case UNKNOWN:
                clearPins();
                Steps.note(status, m == null ? "Chưa thể xác định PIN đã đổi hay chưa." : m, Steps.Tone.AMBER);
                b.scrollPrimary.setText("Về Đầu đọc");
                break;
            case BLOCKED: case CARD_INVALID: case SESSION_LOST: case CARD_CHANGED: case UNAVAILABLE:
                clearPins();
                Steps.note(status, m == null ? "Không thể đổi PIN." : m, Steps.Tone.RED);
                b.scrollPrimary.setText("Về Đầu đọc");
                break;
        }
    }

    @Override
    public void onDestroyView() {
        clearPins();
        SecureScreen.release(getActivity());
        super.onDestroyView();
        b = null;
    }
}
