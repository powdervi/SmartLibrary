package com.smartlibrary.app.ui.admin.card;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.chip.ChipGroup;
import com.smartlibrary.app.R;
import com.smartlibrary.app.model.CardSession;
import com.smartlibrary.app.model.ChipStatus;
import com.smartlibrary.app.model.IssuedCard;
import com.smartlibrary.app.model.Reader;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.repository.CardIssueRepository;
import com.smartlibrary.app.repository.RepositoryProvider;
import com.smartlibrary.app.ui.admin.WizardFragment;
import com.smartlibrary.app.ui.components.Dialogs;
import com.smartlibrary.app.ui.components.Forms;
import com.smartlibrary.app.ui.components.PinPadView;
import com.smartlibrary.app.ui.components.PukOnce;
import com.smartlibrary.app.ui.components.Rows;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.Wizard;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.viewmodel.CardSessionLifecycle;
import com.smartlibrary.app.viewmodel.IssueCardDraft;
import com.smartlibrary.app.viewmodel.IssueCardDraft.Problem;
import com.smartlibrary.app.viewmodel.PatronViewModel;

import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Phát hành thẻ qua Backend thật (M2, Master Spec §9.3): Hồ sơ sinh viên → Đầu đọc (thẻ BLANK trong
 * Card Session đang mở) → PIN ban đầu → Xác nhận → Kết quả (+ PUK một lần nếu Backend trả).
 * <p><b>CHỜ HỢP ĐỒNG M2:</b> {@link RepositoryProvider#cardIssue()} = null → bước Xác nhận khoá nút,
 * không gửi ISSUE_CARD. Kết quả UNKNOWN không tự gửi lại (chuyển đối soát).</p>
 */
public class RemoteIssueCardFragment extends WizardFragment {
    private static final String[] STEPS = {"Sinh viên", "Đầu đọc & thẻ trắng", "PIN ban đầu", "Xác nhận", "Kết quả"};
    private static final String[] TERMS = {"1 năm", "2 năm", "4 năm"};

    private final IssueCardDraft draft = new IssueCardDraft();
    @Nullable private final CardIssueRepository repo = RepositoryProvider.cardIssue();
    private String studentError;
    private int years = 4;
    @Nullable private char[] pinFirst;
    private boolean submitted;
    @Nullable private PukOnce pukView;

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        wz = new Wizard(b, "Phát hành thẻ", STEPS, v -> {
            int st = wz.step();
            if (st <= 0 || st == 4) back(); else step(st - 1);
        });
        draft.setExpiresOn(expiry());
        PatronViewModel pvm = new ViewModelProvider(this).get(PatronViewModel.class);
        pvm.reader.observe(getViewLifecycleOwner(), r -> {
            if (r == null) return;
            if (r.isOk()) { draft.setStudent(r.data); studentError = null; }
            else studentError = r.message;
            if (wz.step() <= 0) step(0);
        });
        device().remoteSession().observe(getViewLifecycleOwner(), l -> {
            draft.setSession(l != null && l.phase() == CardSessionLifecycle.Phase.CONNECTED ? l.session() : null);
            int st = wz.step();
            if (!submitted && (st == 1 || st == 3)) step(st);
        });
        step(0);
        pvm.get(arg("id"));
    }

    private String expiry() {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.YEAR, years);
        return String.format(Locale.US, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    private void step(int i) {
        LinearLayout p = wz.show(i);
        header(null);
        switch (i) {
            case 0: stepStudent(p); break;
            case 1: stepReader(p); break;
            case 2: stepPin(p); break;
            case 3: stepConfirm(p); break;
            default: break;
        }
    }

    // ---------- 0. Sinh viên ----------
    private void stepStudent(LinearLayout p) {
        Reader st = draft.student();
        if (studentError != null) {
            Steps.note(p, studentError, Steps.Tone.RED);
            wz.primary("Đóng", true, v -> back());
            return;
        }
        if (st == null) {
            Steps.caption(p, "Đang tải hồ sơ sinh viên…");
            wz.primary("Tiếp tục", false, null);
            return;
        }
        LinearLayout rows = Steps.infoCard(p, 0);
        Rows.mono(rows, "MSSV", st.studentCode);
        Rows.add(rows, "Họ và tên", st.fullName);
        Rows.add(rows, "Ngày sinh", Fmt.isoDate(st.dateOfBirth));
        Rows.add(rows, "Lớp / Khoa", st.classDepartment == null ? "—" : st.classDepartment);
        List<Problem> pr = draft.problems();
        boolean codeOk = !pr.contains(Problem.STUDENT_CODE_INVALID);
        if (!codeOk) Steps.note(p, IssueCardDraft.message(Problem.STUDENT_CODE_INVALID), Steps.Tone.RED);
        for (String w : draft.warnings()) Steps.note(p, w, Steps.Tone.AMBER);
        Steps.note(p, "Backend kiểm tra sinh viên chưa có thẻ đang hoạt động khi phát hành (Spec §9.3).", Steps.Tone.GRAY);
        wz.primary("Tiếp tục", codeOk, v -> step(1));
    }

    // ---------- 1. Đầu đọc & thẻ trắng ----------
    private void stepReader(LinearLayout p) {
        CardSession s = draft.session();
        if (s == null || s.status == null) {
            Steps.note(p, IssueCardDraft.message(Problem.NO_SESSION), Steps.Tone.AMBER);
            wz.primary("Tiếp tục", false, null);
            wz.secondary("Mở Đầu đọc", v -> go(R.id.reader));
            return;
        }
        LinearLayout rows = Steps.infoCard(p, 0);
        Rows.add(rows, "Đầu đọc", s.readerName == null ? "—" : s.readerName);
        Rows.mono(rows, "CardUID", s.status.cardUid);
        Rows.add(rows, "Applet State", s.status.appletState, ChipStatus.BLANK.equals(s.status.appletState) ? R.color.sl_green_text : R.color.sl_red, true);
        boolean blank = ChipStatus.BLANK.equals(s.status.appletState);
        if (!blank) Steps.note(p, IssueCardDraft.message(Problem.CARD_NOT_BLANK), Steps.Tone.RED);
        else Steps.note(p, "Thẻ trắng hợp lệ. Giữ thẻ trong đầu đọc tới khi phát hành xong.", Steps.Tone.GREEN);
        Steps.caption(p, "Hạn sử dụng thẻ");
        ChipGroup tg = Forms.chips(p, TERMS, years + " năm");
        tg.setOnCheckedStateChangeListener((g, ids) -> {
            String x = Forms.checked(g);
            if (x != null) { years = Integer.parseInt(x.substring(0, 1)); draft.setExpiresOn(expiry()); }
        });
        wz.primary("Tiếp tục", blank, v -> step(2));
        wz.secondary("Mở Đầu đọc", v -> go(R.id.reader));
    }

    // ---------- 2. PIN ban đầu ----------
    private void stepPin(LinearLayout p) {
        if (draft.hasPin() && !draft.problems().contains(Problem.PIN_MISMATCH)) {
            Steps.note(p, "PIN đã được thiết lập. PIN chỉ gửi tới Backend khi phát hành, không lưu trên thiết bị.", Steps.Tone.GREEN);
            wz.primary("Tiếp tục", true, v -> step(3));
            wz.secondary("Nhập lại PIN", v -> { draft.clearPin(); wipeFirst(); step(2); });
            return;
        }
        boolean confirm = pinFirst != null;
        PinPadView pad = Steps.pinPad(p, confirm ? "Nhập lại PIN để xác nhận" : "Sinh viên tự nhập PIN ban đầu (4–6 chữ số)", null, 6);
        pad.setHint("Không chia sẻ PIN với người khác");
        pad.setListener(n -> wz.enablePrimary(n >= 4));
        wz.primary(confirm ? "Xác nhận PIN" : "Tiếp tục", false, v -> {
            char[] val = pad.value().toCharArray();
            pad.clear();
            if (!IssueCardDraft.isValidPin(val)) { Arrays.fill(val, '\0'); pad.showError("PIN gồm 4–6 chữ số"); return; }
            if (!confirm) { pinFirst = val; step(2); return; }
            draft.setPin(pinFirst);
            draft.setPinConfirm(val);
            Arrays.fill(val, '\0');
            wipeFirst();
            if (draft.problems().contains(Problem.PIN_MISMATCH)) {
                draft.clearPin();
                pad.showError("PIN nhập lại không khớp. Nhập lại từ đầu.");
                p.postDelayed(() -> { if (b != null && wz.step() == 2) step(2); }, 900);
                return;
            }
            step(2);
        });
    }

    private void wipeFirst() { if (pinFirst != null) Arrays.fill(pinFirst, '\0'); pinFirst = null; }

    // ---------- 3. Xác nhận ----------
    private void stepConfirm(LinearLayout p) {
        Reader st = draft.student();
        CardSession s = draft.session();
        LinearLayout rows = Steps.infoCard(p, 0);
        Rows.add(rows, "Sinh viên", st == null ? "—" : st.fullName);
        Rows.mono(rows, "MSSV", st == null ? "—" : st.studentCode);
        Rows.add(rows, "Đầu đọc", s == null || s.readerName == null ? "—" : s.readerName);
        Rows.mono(rows, "CardUID", s == null || s.status == null ? "—" : s.status.cardUid);
        Rows.add(rows, "Hạn thẻ", draft.expiresOn());
        Rows.add(rows, "PIN", draft.hasPin() ? "Đã thiết lập (ẩn)" : "Chưa có");
        Rows.add(rows, "PUK", "Theo hợp đồng M2 · chỉ hiển thị một lần");
        List<Problem> pr = draft.problems();
        for (Problem x : pr) Steps.note(p, IssueCardDraft.message(x), Steps.Tone.RED);
        for (String w : draft.warnings()) Steps.note(p, w, Steps.Tone.AMBER);
        if (repo == null) {
            Steps.note(p, "Chờ hợp đồng Backend M2 (POST /cards/issue — Spec §6.5 mới là ĐỀ XUẤT). "
                    + "Ứng dụng chưa gửi ISSUE_CARD; nút phát hành bị khoá.", Steps.Tone.AMBER);
            wz.primary("Phát hành thẻ · chờ API M2", false, null);
            return;
        }
        Steps.note(p, "Không rút thẻ khỏi đầu đọc trong khi ghi. Một thẻ chỉ được phát hành một lần.", Steps.Tone.AMBER);
        wz.primary("Phát hành thẻ", pr.isEmpty(), v -> Dialogs.confirm(requireContext(), R.drawable.ic_card, false,
                "Phát hành thẻ cho " + (st == null ? "" : st.fullName) + "?",
                "ISSUE_CARD sẽ ghi hồ sơ, PIN và PUK lên thẻ trắng. Không thể hoàn tác.",
                "Phát hành", null, x -> submit()));
    }

    private void submit() {
        IssueCardDraft.Command cmd = draft.build();
        if (cmd == null || repo == null || submitted) return;
        submitted = true; // một lần duy nhất — không tự gửi lại
        draft.clearPin();
        wz.processing(true, "Đang phát hành thẻ…", "Backend ghi ISSUE_CARD · không rút thẻ");
        repo.issue(cmd, r -> {
            cmd.wipe();
            if (b == null) { if (r.isOk() && r.data != null && r.data.puk != null) r.data.puk.wipe(); return; }
            wz.processing(false, null, null);
            result(r);
        });
    }

    // ---------- 4. Kết quả ----------
    private void result(Result<IssuedCard> r) {
        LinearLayout p = wz.show(4);
        wz.closeIcon();
        if (r.isOk() && r.data != null) {
            IssuedCard c = r.data;
            Steps.success(p, "Phát hành thẻ thành công", null);
            LinearLayout rows = Steps.infoCard(p, 12);
            Rows.mono(rows, "CardID", String.valueOf(c.cardId));
            Rows.mono(rows, "CardUID", c.cardUid);
            Rows.add(rows, "Phát hành", c.issuanceStatus);
            Rows.add(rows, "Quản lý", c.managementStatus);
            if (c.puk != null) pukView = PukOnce.show(requireActivity(), p, c.puk, null);
            device().refreshStatus();
            wz.primary("Xong", true, v -> back());
        } else if (Result.UNKNOWN_RESULT.equals(r.code)) {
            Steps.note(p, "Chưa xác định được kết quả phát hành. KHÔNG phát hành lại. Đọc lại trạng thái thẻ ở Đầu đọc "
                    + "và kiểm tra Trung tâm đối soát.", Steps.Tone.AMBER).setGravity(Gravity.START);
            wz.primary("Về Đầu đọc", true, v -> goReader());
            wz.secondary("Đối soát", v -> go(R.id.recon));
        } else {
            Steps.note(p, "Phát hành thất bại: " + (r.message == null ? r.code : r.message)
                    + (r.code == null ? "" : "\nMã lỗi: " + r.code), Steps.Tone.RED);
            wz.primary("Đóng", true, v -> back());
            wz.secondary("Về Đầu đọc", v -> goReader());
        }
    }

    @Override
    public void onDestroyView() {
        draft.clearPin();
        wipeFirst();
        if (pukView != null) { pukView.dispose(); pukView = null; }
        super.onDestroyView();
    }
}
