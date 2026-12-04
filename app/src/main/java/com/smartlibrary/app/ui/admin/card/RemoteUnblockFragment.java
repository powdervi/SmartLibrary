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
import com.smartlibrary.app.model.CardWriteResult;
import com.smartlibrary.app.ui.BaseFragment;
import com.smartlibrary.app.ui.components.Forms;
import com.smartlibrary.app.ui.components.Rows;
import com.smartlibrary.app.ui.components.SecureScreen;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.TopBar;
import com.smartlibrary.app.utils.Ui;
import com.smartlibrary.app.viewmodel.CardOpsViewModel;
import com.smartlibrary.app.viewmodel.CardWriteFlow;
import com.smartlibrary.app.viewmodel.CardWriteFlow.State;
import com.smartlibrary.app.viewmodel.UnblockFlow;

import java.util.Map;

/**
 * M3 — Mở khoá / đặt lại PIN bằng PUK qua Backend thật ({@code POST /card-sessions/{id}/unblock}, APDU 2C). PUK + PIN
 * mới gửi trong MỘT lệnh (không có bước xác thực PUK riêng). Ô số dạng mật khẩu, không lưu trạng thái, không autofill,
 * FLAG_SECURE; đọc {@code char[]}, xoá ô khi xác nhận/rời màn. Không lưu, không log PUK/PIN.
 */
public class RemoteUnblockFragment extends BaseFragment {
    private FragmentScrollBinding b;
    private UnblockFlow flow;
    private LinearLayout header, status, form;
    private TextInputLayout fPuk, fNew, fConfirm;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentScrollBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        TopBar.setup(b.bar, true, "Mở khoá PIN bằng PUK", R.drawable.ic_close, v -> back());
        SecureScreen.acquire(getActivity());
        CardOpsViewModel vm = new ViewModelProvider(this).get(CardOpsViewModel.class);
        flow = vm.unblock(device());
        LinearLayout p = b.scrollContent;
        if (flow == null) {
            Steps.note(p, "Mở khoá bằng PUK qua Backend chỉ có khi dùng Card Session thật (Remote).", Steps.Tone.AMBER);
            return;
        }
        Steps.note(p, "PUK là mã 8 chữ số trên phiếu niêm phong khi phát hành thẻ. Sai 5 lần thẻ bị HUỶ vĩnh viễn. "
                + "Đây là mã của THẺ, không phải mật khẩu đăng nhập ứng dụng.", Steps.Tone.AMBER);
        header = Steps.infoCard(p, 12);
        status = new LinearLayout(requireContext());
        status.setOrientation(LinearLayout.VERTICAL);
        p.addView(status);
        form = new LinearLayout(requireContext());
        form.setOrientation(LinearLayout.VERTICAL);
        p.addView(form);
        Steps.section(form, "Sinh viên tự nhập");
        fPuk = secretField(form, "PUK (8 chữ số)", 8);
        fNew = secretField(form, "PIN mới (4–6 chữ số)", 6);
        fConfirm = secretField(form, "Nhập lại PIN mới", 6);
        Steps.caption(form, "Backend gửi PUK và PIN mới trong cùng một lệnh. Thành công: PIN đặt lại 3/3 lượt, PUK 5/5; "
                + "phiên PIN kết thúc — xác thực lại bằng PIN mới.");
        Ui.show(b.scrollFooter, true);
        b.scrollPrimary.setOnClickListener(v -> onPrimary());
        b.scrollSecondary.setVisibility(View.GONE);
        vm.ticks().observe(getViewLifecycleOwner(), t -> render());
        device().remoteSession().observe(getViewLifecycleOwner(), l -> { flow.sync(); render(); });
    }

    static TextInputLayout secretField(ViewGroup parent, String label, int max) {
        TextInputLayout t = Forms.field(parent, label, "", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        t.setEndIconMode(TextInputLayout.END_ICON_PASSWORD_TOGGLE);
        EditText e = t.getEditText();
        if (e != null) {
            e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});
            e.setSaveEnabled(false);
            e.setLongClickable(false);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        }
        return t;
    }

    static char[] chars(TextInputLayout t) {
        Editable e = t.getEditText() == null ? null : t.getEditText().getText();
        if (e == null) return new char[0];
        char[] out = new char[e.length()];
        e.getChars(0, e.length(), out, 0);
        return out;
    }

    static void clear(TextInputLayout... fields) {
        for (TextInputLayout t : fields) {
            if (t != null && t.getEditText() != null && t.getEditText().getText() != null) t.getEditText().getText().clear();
        }
    }

    private void onPrimary() {
        if (!flow.canSubmit()) {
            if (!flow.isBusy()) back();
            return; // đang kiểm/gửi: bỏ qua bấm thêm
        }
        boolean started = flow.submit(chars(fPuk), chars(fNew), chars(fConfirm)); // flow ghi đè các mảng
        if (started || flow.fieldErrors().isEmpty()) clear(fPuk, fNew, fConfirm);
        else Ui.shake(b.scrollContent);
    }

    private void render() {
        if (b == null || flow == null) return;
        State st = flow.state();
        header.removeAllViews();
        CardWriteFlow.Target t = flow.target();
        if (t != null) {
            Rows.mono(header, "CardUID", t.cardUid);
            Rows.add(header, "Thẻ trong hệ thống (CardID)", "#" + t.cardId);
            Rows.add(header, "Đầu đọc", t.readerName == null ? "—" : t.readerName);
        }
        if (st != State.SUCCEEDED) {
            if (flow.pinTriesLeft() >= 0) Rows.add(header, "Lần thử PIN còn lại", flow.pinTriesLeft() + "/3");
            if (flow.pukTriesLeft() >= 0) Rows.add(header, "Lần thử PUK còn lại", flow.pukTriesLeft() + "/5");
        }
        status.removeAllViews();
        Ui.show(form, flow.canSubmit() || flow.isBusy());
        for (TextInputLayout f : new TextInputLayout[]{fPuk, fNew, fConfirm}) f.setEnabled(flow.canSubmit());
        Map<String, String> fe = flow.fieldErrors();
        fPuk.setError(fe.get(UnblockFlow.F_PUK));
        fNew.setError(fe.get(UnblockFlow.F_NEW));
        fConfirm.setError(fe.get(UnblockFlow.F_CONFIRM));
        b.scrollPrimary.setEnabled(!flow.isBusy());
        String m = flow.message();
        switch (st) {
            case EDITING:
                b.scrollPrimary.setText("Mở khoá thẻ");
                break;
            case CHECKING:
                Steps.note(status, "Đang kiểm tra phiên và CardID…", Steps.Tone.BLUE);
                b.scrollPrimary.setText("Đang kiểm tra…");
                break;
            case SENDING:
                Steps.note(status, "Đang mở khoá trên thẻ… Không rút thẻ.", Steps.Tone.BLUE);
                b.scrollPrimary.setText("Đang mở khoá…");
                break;
            case WRONG_SECRET: case REJECTED:
                if (m != null) Steps.note(status, m, Steps.Tone.RED);
                b.scrollPrimary.setText("Mở khoá thẻ");
                break;
            case SUCCEEDED: {
                clear(fPuk, fNew, fConfirm);
                CardWriteResult r = flow.result();
                Steps.success(status, "Đã mở khoá thẻ", "PIN mới có hiệu lực. Về Đầu đọc và xác thực bằng PIN mới để đọc dữ liệu thẻ.");
                LinearLayout card = Steps.infoCard(status, 12);
                if (t != null) Rows.mono(card, "CardUID", t.cardUid);
                if (r != null) {
                    Rows.add(card, "CardID", r.cardId == null ? (t == null ? "—" : "#" + t.cardId) : "#" + r.cardId);
                    Rows.add(card, "Trạng thái thẻ", r.appletState == null ? "Đang đọc lại ở Đầu đọc" : r.appletState);
                    if (r.pinTriesLeft >= 0) Rows.add(card, "Lần thử PIN", r.pinTriesLeft + "/3");
                    if (r.pukTriesLeft >= 0) Rows.add(card, "Lần thử PUK", r.pukTriesLeft + "/5");
                }
                b.scrollPrimary.setText("Về Đầu đọc");
                break;
            }
            case UNKNOWN:
                clear(fPuk, fNew, fConfirm);
                Steps.note(status, m == null ? "Chưa thể xác định thẻ đã được mở khoá hay chưa." : m, Steps.Tone.AMBER);
                b.scrollPrimary.setText("Về Đầu đọc");
                break;
            default:
                clear(fPuk, fNew, fConfirm);
                Steps.note(status, m == null ? "Không thể mở khoá." : m, Steps.Tone.RED);
                b.scrollPrimary.setText("Về Đầu đọc");
        }
    }

    @Override
    public void onDestroyView() {
        clear(fPuk, fNew, fConfirm);
        SecureScreen.release(getActivity());
        super.onDestroyView();
        b = null;
    }
}
