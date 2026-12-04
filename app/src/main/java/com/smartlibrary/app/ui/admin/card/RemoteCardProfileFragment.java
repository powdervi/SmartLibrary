package com.smartlibrary.app.ui.admin.card;

import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.textfield.TextInputLayout;
import com.smartlibrary.app.R;
import com.smartlibrary.app.databinding.FragmentScrollBinding;
import com.smartlibrary.app.model.ProtectedProfile;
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
import com.smartlibrary.app.viewmodel.IssueCardDraft;
import com.smartlibrary.app.viewmodel.ProfileWriteFlow;

import java.util.Map;

/**
 * M3 — Sửa hồ sơ TRÊN CHIP qua Backend thật ({@code PATCH /card-sessions/{id}/profile}, APDU 31 SET_INFO 84B).
 * Chỉ họ tên / ngày sinh / lớp-khoa; MSSV, CardID, hạn thẻ giữ nguyên. Cần phiên đã VERIFY_PIN. Giá trị điền sẵn là dữ
 * liệu ĐỌC TỪ CHIP (GET_INFO), không phải MySQL.
 */
public class RemoteCardProfileFragment extends BaseFragment {
    private FragmentScrollBinding b;
    private ProfileWriteFlow flow;
    private LinearLayout header, status, form;
    private TextInputLayout fName, fDob, fClass;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle s) {
        b = FragmentScrollBinding.inflate(i, c, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        TopBar.setup(b.bar, true, "Sửa hồ sơ trên chip", R.drawable.ic_close, v -> back());
        SecureScreen.acquire(getActivity()); // dữ liệu chip sau PIN
        CardOpsViewModel vm = new ViewModelProvider(this).get(CardOpsViewModel.class);
        flow = vm.profile(device());
        LinearLayout p = b.scrollContent;
        if (flow == null) {
            Steps.note(p, "Sửa hồ sơ chip qua Backend chỉ có khi dùng Card Session thật (Remote).", Steps.Tone.AMBER);
            return;
        }
        Steps.note(p, "Ghi họ tên, ngày sinh, lớp/khoa lên CHIP (SET_INFO). MSSV, CardID và hạn thẻ không đổi. "
                + "Hồ sơ sinh viên trong MySQL quản lý ở mục Bạn đọc; đồng bộ/đối soát do Backend.", Steps.Tone.BLUE);
        header = Steps.infoCard(p, 12);
        status = new LinearLayout(requireContext());
        status.setOrientation(LinearLayout.VERTICAL);
        p.addView(status);
        form = new LinearLayout(requireContext());
        form.setOrientation(LinearLayout.VERTICAL);
        p.addView(form);
        ProtectedProfile cur = flow.current();
        Steps.section(form, "Giá trị mới (điền sẵn từ chip)");
        fName = Forms.field(form, "Họ và tên (tối đa " + ProfileWriteFlow.NAME_BYTES + " byte UTF-8)",
                cur == null ? "" : cur.fullName, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        fDob = Forms.field(form, "Ngày sinh (yyyy-MM-dd)", cur == null || cur.birthDate == null ? "" : cur.birthDate,
                InputType.TYPE_CLASS_DATETIME | InputType.TYPE_DATETIME_VARIATION_DATE);
        fClass = Forms.field(form, "Lớp / Khoa (tối đa " + ProfileWriteFlow.CLASS_BYTES + " byte UTF-8)",
                cur == null || cur.classDepartment == null ? "" : cur.classDepartment, InputType.TYPE_CLASS_TEXT);
        Ui.show(b.scrollFooter, true);
        b.scrollPrimary.setOnClickListener(v -> onPrimary());
        b.scrollSecondary.setVisibility(View.GONE);
        vm.ticks().observe(getViewLifecycleOwner(), t -> render());
        device().remoteSession().observe(getViewLifecycleOwner(), l -> { flow.sync(); render(); });
    }

    private void onPrimary() {
        if (!flow.canSubmit()) {
            if (!flow.isBusy()) back();
            return;
        }
        if (!flow.submit(Forms.text(fName), Forms.text(fDob), Forms.text(fClass)) && !flow.fieldErrors().isEmpty()) {
            Ui.shake(b.scrollContent);
        }
    }

    private void render() {
        if (b == null || flow == null) return;
        State st = flow.state();
        header.removeAllViews();
        CardWriteFlow.Target t = flow.target();
        ProtectedProfile cur = flow.current();
        if (t != null) {
            Rows.mono(header, "CardUID", t.cardUid);
            Rows.add(header, "CardID (MySQL)", "#" + t.cardId);
        }
        if (cur != null) {
            Rows.mono(header, "MSSV trên chip (không đổi)", cur.studentCode);
            Rows.add(header, "Hạn thẻ trên chip (không đổi)", cur.expiryDate == null ? "—" : cur.expiryDate);
        }
        status.removeAllViews();
        Ui.show(form, flow.canSubmit() || flow.isBusy());
        for (TextInputLayout f : new TextInputLayout[]{fName, fDob, fClass}) f.setEnabled(flow.canSubmit());
        Map<String, String> fe = flow.fieldErrors();
        fName.setError(fe.get(ProfileWriteFlow.F_NAME));
        fDob.setError(fe.get(ProfileWriteFlow.F_DOB));
        fClass.setError(fe.get(ProfileWriteFlow.F_CLASS));
        fName.setHelperText(IssueCardDraft.utf8Bytes(Forms.text(fName)) + "/" + ProfileWriteFlow.NAME_BYTES + " byte");
        b.scrollPrimary.setEnabled(!flow.isBusy());
        String m = flow.message();
        switch (st) {
            case EDITING:
                b.scrollPrimary.setText("Ghi hồ sơ lên chip");
                break;
            case CHECKING:
                Steps.note(status, "Đang kiểm tra phiên và CardID…", Steps.Tone.BLUE);
                b.scrollPrimary.setText("Đang kiểm tra…");
                break;
            case SENDING:
                Steps.note(status, "Đang ghi hồ sơ lên chip… Không rút thẻ.", Steps.Tone.BLUE);
                b.scrollPrimary.setText("Đang ghi…");
                break;
            case REJECTED:
                if (m != null) Steps.note(status, m, Steps.Tone.RED);
                b.scrollPrimary.setText("Ghi hồ sơ lên chip");
                break;
            case SUCCEEDED: {
                com.smartlibrary.app.model.CardWriteResult r = flow.result();
                Steps.success(status, "Đã ghi hồ sơ lên chip", "Màn Đầu đọc đang đọc lại hồ sơ từ chip (GET_INFO) để đối chiếu.");
                if (r != null && Boolean.FALSE.equals(r.verified)) {
                    Steps.note(status, "Thẻ báo ghi xong nhưng Backend chưa đọc lại được để xác nhận — kiểm tra hồ sơ ở màn Đầu đọc.", Steps.Tone.AMBER);
                }
                if (r != null && Boolean.FALSE.equals(r.mysqlSynced)) {
                    Steps.note(status, "Chip đã đổi nhưng hồ sơ MySQL CHƯA được cập nhật. Sửa sinh viên ở mục Bạn đọc để khớp với chip.", Steps.Tone.AMBER);
                } else if (r != null && Boolean.TRUE.equals(r.mysqlSynced)) {
                    Steps.caption(status, "Hồ sơ sinh viên trong MySQL đã được Backend cập nhật theo chip.");
                }
                b.scrollPrimary.setText("Về Đầu đọc");
                break;
            }
            case UNKNOWN:
                Steps.note(status, m == null ? "Chưa thể xác định hồ sơ đã ghi hay chưa." : m, Steps.Tone.AMBER);
                b.scrollPrimary.setText("Về Đầu đọc");
                break;
            default:
                Steps.note(status, m == null ? "Không thể ghi hồ sơ." : m, Steps.Tone.RED);
                b.scrollPrimary.setText("Về Đầu đọc");
        }
    }

    @Override
    public void onDestroyView() {
        SecureScreen.release(getActivity());
        super.onDestroyView();
        b = null;
    }
}
