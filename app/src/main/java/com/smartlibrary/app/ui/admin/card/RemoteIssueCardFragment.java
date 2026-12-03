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
import com.smartlibrary.app.model.OneTimeSecret;
import com.smartlibrary.app.model.Reader;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.repository.CardIssueRepository;
import com.smartlibrary.app.repository.RepositoryProvider;
import com.smartlibrary.app.repository.remote.RemoteCalls;
import com.smartlibrary.app.ui.admin.WizardFragment;
import com.smartlibrary.app.ui.components.Dialogs;
import com.smartlibrary.app.ui.components.Forms;
import com.smartlibrary.app.ui.components.PinPadView;
import com.smartlibrary.app.ui.components.PukOnce;
import com.smartlibrary.app.ui.components.Rows;
import com.smartlibrary.app.ui.components.Steps;
import com.smartlibrary.app.ui.components.Wizard;
import com.smartlibrary.app.utils.Fmt;
import com.smartlibrary.app.utils.PrefsPendingIssueStore;
import com.smartlibrary.app.viewmodel.AfterIssueRefresh;
import com.smartlibrary.app.viewmodel.CardSessionLifecycle;
import com.smartlibrary.app.viewmodel.IssueCardDraft;
import com.smartlibrary.app.viewmodel.IssueCardDraft.Problem;
import com.smartlibrary.app.viewmodel.IssueFlow;
import com.smartlibrary.app.viewmodel.IssueRegistry;
import com.smartlibrary.app.viewmodel.IssueSessionGate;
import com.smartlibrary.app.viewmodel.PatronViewModel;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Phát hành thẻ qua Backend thật — REST M2 v1.0 APPROVED §1, §2, §5 (Backend 6ca55a2), Master Spec v1.1 §9.3:
 * Hồ sơ sinh viên → Đầu đọc (thẻ BLANK) → PIN (sinh viên nhập) → PUK của thủ thư → Xác nhận → Kết quả.
 * <ul>
 *   <li>PUK do app sinh ({@code SecureRandom}, 8 số) và hiển thị cho thủ thư TRƯỚC khi gửi; chỉ gửi sau khi thủ thư
 *   xác nhận đã lưu. Response không có PUK.</li>
 *   <li>Một {@link IssueFlow} cho mỗi lần phát hành (key + PUK cố định). Không tự gửi lại; "Gửi lại yêu cầu cũ" dùng
 *   cùng key + cùng body. UNKNOWN → khoá, chỉ đối soát.</li>
 *   <li>Flow sống trong {@link IssueRegistry} (RAM) nên rời màn hình không mất khả năng retry/đối soát.</li>
 * </ul>
 */
public class RemoteIssueCardFragment extends WizardFragment {
    private static final String[] STEPS = {"Sinh viên", "Đầu đọc & thẻ trắng", "PIN sinh viên", "PUK của thủ thư", "Xác nhận", "Kết quả"};
    private static final String[] TERMS = {"1 năm", "2 năm", "4 năm"};
    private static final int RESULT = 5;

    private final IssueCardDraft draft = new IssueCardDraft();
    @Nullable private final CardIssueRepository repo = RepositoryProvider.cardIssue();
    private final IssueRegistry registry = IssueRegistry.get();
    private String studentError;
    private int years = 4;
    @Nullable private char[] pinFirst;
    @Nullable private IssueFlow flow;
    /** Flow đã yêu cầu GET_STATUS sau khi phát hành. refreshStatus() phát lại remoteSession → observer gọi result(); không gọi lại để tránh vòng lặp (M2B.4 BUG-2). */
    private final AfterIssueRefresh afterRefresh = new AfterIssueRefresh();
    /** BL-3: kiểm phiên ở bước Xác nhận (một gate cho mỗi flow). */
    @Nullable private IssueSessionGate gate;
    /** Đầu đọc thủ thư chọn ở bước 2 (phiên mới khi kết nối lại phải cùng đầu đọc). */
    @Nullable private String chosenReader;
    @Nullable private PukOnce pukView;
    @Nullable private CardSession current;

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle s) {
        registry.attachStore(new PrefsPendingIssueStore(requireContext()));
        wz = new Wizard(b, "Phát hành thẻ", STEPS, v -> {
            int st = wz.step();
            if (st <= 0 || st == RESULT) leave();
            else if (st == 3) { cancelFlow(); step(2); }
            else step(st - 1);
        });
        draft.setValidityYears(years);
        PatronViewModel pvm = new ViewModelProvider(this).get(PatronViewModel.class);
        pvm.reader.observe(getViewLifecycleOwner(), r -> {
            if (r == null) return;
            if (r.isOk()) { draft.setStudent(r.data); studentError = null; attachExisting(); }
            else studentError = r.message;
            if (wz.step() <= 0 && flow == null) step(0);
        });
        device().remoteSession().observe(getViewLifecycleOwner(), l -> {
            current = l != null && l.phase() == CardSessionLifecycle.Phase.CONNECTED ? l.session() : null;
            draft.setSession(current);
            int st = wz.step();
            if (st == 1 || st == 4) step(st);
            else if (st == RESULT && flow != null && !flow.isBusy()) result();
        });
        step(0);
        pvm.get(arg("id"));
    }

    private long studentId() {
        Reader st = draft.student();
        try {
            return st == null ? -1 : Long.parseLong(st.id);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Sinh viên đã có lần phát hành chưa kết thúc (RAM hoặc dấu vết sau khi app bị đóng) → vào thẳng Kết quả. */
    private void attachExisting() {
        long id = studentId();
        if (id <= 0 || flow != null) return;
        IssueFlow f = registry.find(id);
        if (f == null) return;
        if (f.blocksNewIssue()) {
            bind(f);
            result();
        } else {
            registry.forget(id);
        }
    }

    private void bind(IssueFlow f) {
        flow = f;
        f.setListener(x -> { if (b != null && wz.step() == RESULT) result(); else if (b != null && wz.step() == 3) step(3); });
    }

    private void step(int i) {
        LinearLayout p = wz.show(i);
        header(null);
        switch (i) {
            case 0: stepStudent(p); break;
            case 1: stepReader(p); break;
            case 2: stepPin(p); break;
            case 3: stepPuk(p); break;
            case 4: stepConfirm(p); break;
            default: break;
        }
    }

    // ---------- 0. Sinh viên ----------
    private void stepStudent(LinearLayout p) {
        Reader st = draft.student();
        if (studentError != null) {
            Steps.note(p, studentError, Steps.Tone.RED);
            wz.primary("Đóng", true, v -> leave());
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
        Rows.add(rows, "Ngày sinh", st.dateOfBirth == null ? "— (bắt buộc)" : Fmt.isoDate(st.dateOfBirth));
        Rows.add(rows, "Lớp / Khoa", st.classDepartment == null ? "—" : st.classDepartment);
        Rows.add(rows, "Dung lượng trên thẻ", "Họ tên " + IssueCardDraft.utf8Bytes(st.fullName) + "/" + IssueCardDraft.FULL_NAME_BYTES
                + " byte · Lớp/Khoa " + IssueCardDraft.utf8Bytes(st.classDepartment) + "/" + IssueCardDraft.CLASS_DEPARTMENT_BYTES + " byte");
        List<Problem> pr = draft.profileProblems();
        for (Problem x : pr) Steps.note(p, IssueCardDraft.message(x), Steps.Tone.RED);
        if (!pr.isEmpty()) Steps.note(p, "Sửa hồ sơ sinh viên trước khi phát hành. Ứng dụng và Backend không tự cắt dữ liệu.", Steps.Tone.GRAY);
        else Steps.note(p, "Backend kiểm tra lại hồ sơ và việc sinh viên chưa có thẻ hiện hành khi phát hành.", Steps.Tone.GRAY);
        wz.primary("Tiếp tục", pr.isEmpty(), v -> step(1));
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
        boolean blank = ChipStatus.BLANK.equals(s.status.appletState);
        Rows.add(rows, "Applet State", s.status.appletState, blank ? R.color.sl_green_text : R.color.sl_red, true);
        if (!blank) Steps.note(p, IssueCardDraft.message(Problem.CARD_NOT_BLANK), Steps.Tone.RED);
        else Steps.note(p, "Thẻ trắng hợp lệ. CardID do Backend sinh khi phát hành. Giữ thẻ trong đầu đọc tới khi xong.", Steps.Tone.GREEN);
        Steps.caption(p, "Hạn sử dụng thẻ (tối đa " + IssueCardDraft.MAX_VALIDITY_YEARS + " năm, giờ Việt Nam)");
        ChipGroup tg = Forms.chips(p, TERMS, years + " năm");
        tg.setOnCheckedStateChangeListener((g, ids) -> {
            String x = Forms.checked(g);
            if (x != null) { years = Integer.parseInt(x.substring(0, 1)); draft.setValidityYears(years); step(1); }
        });
        Rows.add(Steps.infoCard(p, 8), "Hạn thẻ", Fmt.isoDate(draft.expiresOn()));
        boolean expOk = draft.isValidExpiry(draft.expiresOn());
        if (!expOk) Steps.note(p, IssueCardDraft.message(Problem.EXPIRY_INVALID), Steps.Tone.RED);
        wz.primary("Tiếp tục", blank && expOk, v -> { chosenReader = s.readerName; step(2); });
        wz.secondary("Mở Đầu đọc", v -> go(R.id.reader));
    }

    // ---------- 2. PIN (sinh viên nhập) ----------
    private void stepPin(LinearLayout p) {
        if (draft.hasPin() && !draft.problems().contains(Problem.PIN_MISMATCH)) {
            Steps.note(p, "Sinh viên đã đặt PIN. PIN chỉ gửi tới Backend khi phát hành, không lưu trên thiết bị.", Steps.Tone.GREEN);
            wz.primary("Tiếp tục", true, v -> step(3));
            wz.secondary("Nhập lại PIN", v -> { draft.clearPin(); wipeFirst(); step(2); });
            return;
        }
        boolean confirm = pinFirst != null;
        PinPadView pad = Steps.pinPad(p, confirm ? "Sinh viên nhập lại PIN để xác nhận" : "Sinh viên tự đặt PIN (4–6 chữ số)",
                "Thủ thư không hỏi, không ghi lại PIN", 6);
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

    // ---------- 3. PUK của thủ thư ----------
    private void stepPuk(LinearLayout p) {
        if (repo == null) {
            Steps.note(p, "Phát hành qua Backend đang tắt (smartlib.remoteCardIssue=false). Không gửi ISSUE_CARD.", Steps.Tone.AMBER);
            wz.primary("Tiếp tục", false, null);
            return;
        }
        if (flow == null) {
            IssueCardDraft.Command cmd = draft.build();
            if (cmd == null) {
                for (Problem x : draft.problems()) Steps.note(p, IssueCardDraft.message(x), Steps.Tone.RED);
                wz.primary("Tiếp tục", false, null);
                return;
            }
            IssueFlow f = registry.start(cmd); // PIN chuyển vào flow; sinh key + PUK đúng một lần
            draft.clearPin();
            if (f == null) {
                Steps.note(p, "Sinh viên này đang có lần phát hành chưa có kết quả cuối. Không tạo lần phát hành mới.", Steps.Tone.RED);
                wz.primary("Xem lần phát hành", true, v -> { attachExisting(); if (flow != null) result(); });
                return;
            }
            bind(f);
        }
        Steps.note(p, "PUK thuộc quyền quản lý của thủ thư (không giao cho sinh viên). Dùng để mở khoá khi sinh viên "
                + "nhập sai PIN 3 lần và để gia hạn thẻ về sau.", Steps.Tone.GRAY);
        OneTimeSecret shown = flow.pukForDisplay();
        if (shown != null) {
            if (pukView != null) pukView.dispose();
            pukView = PukOnce.show(requireActivity(), p, shown, () -> {
                pukView = null;
                if (flow != null) flow.acknowledgePuk();
            });
        } else if (flow.isPukAcknowledged()) {
            Steps.note(p, "Thủ thư đã xác nhận lưu PUK. PUK không hiển thị lại.", Steps.Tone.GREEN);
        }
        wz.primary("Tiếp tục", flow.isPukAcknowledged(), v -> step(4));
    }

    // ---------- 4. Xác nhận ----------
    private void stepConfirm(LinearLayout p) {
        Reader st = draft.student();
        IssueFlow f = flow;
        if (f == null || repo == null) { step(3); return; }
        LinearLayout rows = Steps.infoCard(p, 0);
        Rows.add(rows, "Sinh viên", st == null ? "—" : st.fullName);
        Rows.mono(rows, "MSSV", st == null ? "—" : st.studentCode);
        IssueSessionGate g = gate();
        String reader = g == null ? null : g.expectedReader();
        Rows.add(rows, "Đầu đọc", reader == null ? "—" : reader);
        Rows.add(rows, "Hạn thẻ", Fmt.isoDate(f.expiresOn));
        Rows.add(rows, "PIN", "Sinh viên đã đặt (ẩn)");
        Rows.add(rows, "PUK", f.isPukAcknowledged() ? "Thủ thư đã lưu (ẩn)" : "Chưa xác nhận");
        Rows.add(rows, "CardID", "Backend sinh khi phát hành");
        if (g == null) {
            Steps.note(p, "Card Session qua Backend đang tắt. Không gửi ISSUE_CARD.", Steps.Tone.AMBER);
            wz.primary("Phát hành thẻ", false, null);
            return;
        }
        // BL-3: chỉ cho phát hành khi vừa GET_STATUS thấy BLANK trên đúng phiên còn sống (cũng làm mới idle 2 phút).
        IssueSessionGate.State gs = g.state();
        switch (gs) {
            case CHECKING:
                Steps.note(p, "Đang kiểm tra phiên đầu đọc (GET_STATUS)…", Steps.Tone.GRAY);
                wz.primary("Phát hành thẻ", false, null);
                break;
            case RECONNECTING:
                Steps.note(p, "Đang mở phiên mới trên " + reader + "…", Steps.Tone.GRAY);
                wz.primary("Phát hành thẻ", false, null);
                break;
            case BLANK_OK:
                Steps.note(p, "Phiên hợp lệ · thẻ BLANK (vừa kiểm). Nếu quá 1 phút chưa phát hành, app sẽ kiểm lại trước.",
                        Steps.Tone.GREEN);
                Steps.note(p, "Không rút thẻ khỏi đầu đọc trong khi ghi. Một thẻ chỉ được phát hành một lần.", Steps.Tone.AMBER);
                wz.primary("Phát hành thẻ", f.canSend(), v -> {
                    if (!g.allowsIssue()) { g.check(); return; } // kết quả kiểm đã cũ → kiểm lại, không gửi
                    Dialogs.confirm(requireContext(), R.drawable.ic_card, false,
                            "Phát hành thẻ cho " + (st == null ? "" : st.fullName) + "?",
                            "ISSUE_CARD ghi hồ sơ, PIN và PUK lên thẻ trắng. Không thể hoàn tác.",
                            "Phát hành", null, x -> send());
                });
                wz.secondary("Kiểm tra lại", v -> g.check());
                break;
            case EXPIRED: {
                String code = g.sessionErrorCode();
                Steps.note(p, "Phiên đầu đọc đã hết hạn hoặc đã đóng" + (code == null ? "" : " (" + code + ")")
                        + ". Không phát hành trên phiên cũ.\nGiữ nguyên thẻ trong đầu đọc, mở phiên mới trên " + reader
                        + "; app kiểm tra lại BLANK rồi thủ thư mới bấm Phát hành. PIN, PUK và mã giao dịch giữ nguyên.",
                        Steps.Tone.RED).setGravity(Gravity.START);
                wz.primary("Mở phiên mới", true, v -> reconnect(g));
                break;
            }
            case READER_BUSY:
                Steps.note(p, "Đầu đọc đang bận (CARD_READER_BUSY) — có bên khác đang dùng " + reader
                        + ". Không phát hành. Đợi đầu đọc rảnh rồi thử mở phiên lại.", Steps.Tone.RED).setGravity(Gravity.START);
                wz.primary("Thử mở phiên lại", true, v -> reconnect(g));
                break;
            case WRONG_READER:
                Steps.note(p, "Phiên hiện tại ở đầu đọc " + (current == null ? "—" : current.readerName)
                        + ", khác đầu đọc đã chọn (" + reader + "). Không phát hành. Rút thẻ trong Đầu đọc rồi mở phiên "
                        + "trên đúng đầu đọc.", Steps.Tone.RED).setGravity(Gravity.START);
                wz.primary("Phát hành thẻ", false, null);
                wz.secondary("Mở Đầu đọc", v -> go(R.id.reader));
                break;
            case NOT_BLANK:
                Steps.note(p, "Thẻ trong đầu đọc không còn BLANK" + (g.observedState() == null ? "" : " (" + g.observedState() + ")")
                        + ". Dừng phát hành — không gửi ISSUE_CARD. Kiểm tra lại thẻ đang cắm.", Steps.Tone.RED)
                        .setGravity(Gravity.START);
                wz.primary("Phát hành thẻ", false, null);
                wz.secondary("Kiểm tra lại", v -> g.check());
                break;
            case UNAVAILABLE: {
                Result<?> e = g.lastError();
                Steps.note(p, "Chưa kiểm tra được phiên" + errSuffix(e) + ". Phiên vẫn được giữ; kiểm tra lại trước khi phát hành.",
                        Steps.Tone.AMBER).setGravity(Gravity.START);
                wz.primary("Kiểm tra lại", true, v -> g.check());
                break;
            }
            case UNCHECKED:
            default:
                Steps.note(p, "Chưa kiểm tra phiên đầu đọc (hoặc kết quả kiểm đã cũ). Kiểm tra trước khi phát hành.",
                        Steps.Tone.AMBER);
                wz.primary("Kiểm tra phiên", true, v -> g.check());
                // Tự kiểm tối đa một lần cho mỗi sessionId (vẽ lại liên tục không gây lặp request — xem BUG-2).
                p.post(() -> { if (b != null && wz.step() == 4 && gate == g) g.autoCheck(); });
                break;
        }
    }

    /** Gate của flow hiện tại (tạo khi vào bước Xác nhận); null ở chế độ không có Card Session Remote. */
    @Nullable
    private IssueSessionGate gate() {
        if (gate == null) {
            CardSessionLifecycle life = device().sessionLifecycle();
            if (life == null) return null;
            String reader = chosenReader != null ? chosenReader
                    : current != null ? current.readerName : device().selectedReader();
            gate = new IssueSessionGate(life, reader, android.os.SystemClock::elapsedRealtime);
        }
        gate.setListener(() -> { if (b != null && wz.step() == 4) step(4); });
        return gate;
    }

    /** Người dùng bấm mở phiên mới trên đúng đầu đọc đã chọn. KHÔNG tự gửi ISSUE sau khi kết nối lại. */
    private void reconnect(IssueSessionGate g) {
        String r = g.expectedReader();
        if (r != null) device().selectReader(r);
        if (!device().openSession()) toast("Đầu đọc đang có phiên hoặc thao tác khác. Đợi rồi thử lại.");
    }

    private void send() {
        IssueFlow f = flow;
        if (f == null || repo == null) return;
        if (f.state() == IssueFlow.State.READY) {
            // Lần gửi đầu: bắt buộc đúng phiên vừa kiểm BLANK (gắn phiên mới nếu đã kết nối lại; giữ key + PUK).
            IssueSessionGate g = gate;
            if (g == null || !g.prepare(f)) {
                toast("Phiên đầu đọc cần được kiểm tra lại trước khi phát hành.");
                step(4);
                return;
            }
        }
        if (!registry.send(f, repo)) {
            toast("Đang có giao dịch phát hành/đối soát khác. Đợi kết quả.");
            return;
        }
        result();
    }

    // ---------- 5. Kết quả ----------
    private void result() {
        IssueFlow f = flow;
        if (f == null || b == null) return;
        LinearLayout p = wz.show(RESULT);
        wz.closeIcon();
        switch (f.state()) {
            case SENDING:
                wz.processing(true, "Đang phát hành thẻ…", "Backend ghi ISSUE_CARD · không rút thẻ");
                return;
            case RECONCILING:
                wz.processing(true, "Đang đối soát…", "Backend đọc GET_STATUS · không gửi lệnh ghi");
                return;
            default:
                wz.processing(false, null, null);
        }
        switch (f.state()) {
            case SUCCEEDED: renderSuccess(p, f); break;
            case RETRY_SAME: renderRetry(p, f); break;
            case UNKNOWN: renderUnknown(p, f); break;
            case UNVERIFIED: renderUnverified(p, f); break;
            case FAILED: renderFailed(p, f); break;
            default: step(3); break;
        }
    }

    private void renderSuccess(LinearLayout p, IssueFlow f) {
        IssuedCard c = f.issued();
        Steps.success(p, c != null && c.isReconciled() ? "Đã xác minh: thẻ đã được phát hành" : "Phát hành thẻ thành công", null);
        LinearLayout rows = Steps.infoCard(p, 12);
        if (c != null) {
            Rows.mono(rows, "CardID", c.cardUid);
            Rows.mono(rows, "Mã thẻ (DB)", String.valueOf(c.cardId));
            Rows.add(rows, "Phát hành / Quản lý", c.issuanceStatus + " · " + c.managementStatus);
            Rows.add(rows, "Hạn thẻ", Fmt.isoDate(c.expiresOn));
            Rows.mono(rows, "Giao dịch", "#" + c.operationId + " · " + c.operationStatus + (c.replayed ? " · replay" : ""));
            if (c.chip != null) Rows.add(rows, "Thẻ", c.chip.appletState + " · PIN " + c.chip.pinTriesLeft + "/3 · PUK " + c.chip.pukTriesLeft + "/5");
        } else {
            Rows.add(rows, "Xác minh", "GET_STATUS: thẻ đã gắn với sinh viên này trên Backend");
        }
        Steps.note(p, "PUK là mã thủ thư đã lưu trước khi phát hành. Ứng dụng đã xoá PIN/PUK khỏi bộ nhớ và không hiển thị lại.",
                Steps.Tone.GRAY);
        if (afterRefresh.shouldRefresh(f)) device().refreshStatus(); // BUG-2: đúng một GET_STATUS cho mỗi flow
        wz.primary("Xong", true, v -> leave());
    }

    private void renderRetry(LinearLayout p, IssueFlow f) {
        Steps.note(p, "Chưa nhận được kết quả phát hành" + errSuffix(f.lastError()) + "\n\nKHÔNG tạo lần phát hành mới. "
                + "Bấm \"Gửi lại yêu cầu cũ\" để gửi đúng yêu cầu trước (cùng mã giao dịch, cùng PIN/PUK): Backend trả kết quả "
                + "đã ghi nhận và không ghi thẻ lần hai. Giữ nguyên thẻ trong đầu đọc.", Steps.Tone.AMBER).setGravity(Gravity.START);
        txRows(p, f);
        wz.primary("Gửi lại yêu cầu cũ", f.canSend(), v -> send());
        wz.secondary("Để sau", v -> leave());
    }

    private void renderUnknown(LinearLayout p, IssueFlow f) {
        Steps.note(p, "Chưa xác định được thẻ đã được ghi hay chưa (CARD_OPERATION_UNKNOWN). Phát hành lại cho sinh viên này "
                + "bị khoá. Cắm lại CHÍNH thẻ đó vào đầu đọc rồi đối soát.\nNếu đối soát thành công, PUK của thẻ là PUK thủ thư "
                + "đã lưu trước khi phát hành.", Steps.Tone.AMBER).setGravity(Gravity.START);
        txRows(p, f);
        Result<?> e = f.lastError();
        if (e != null && !IssueFlow.CARD_OPERATION_UNKNOWN.equals(e.code)) {
            String obs = f.observedState();
            Steps.note(p, "Đối soát gần nhất: " + (e.message == null ? e.code : e.message)
                    + (obs == null ? "" : "\nThẻ đọc được: " + obs + (ChipStatus.BLANK.equals(obs)
                    ? " — thẻ trắng không chứng minh được là thẻ đã nhận lệnh; giao dịch vẫn UNKNOWN." : " — không phải thẻ của giao dịch.")),
                    Steps.Tone.RED).setGravity(Gravity.START);
        }
        boolean canRec = current != null && repo != null;
        if (!canRec) Steps.note(p, "Chưa có phiên đầu đọc. Mở Đầu đọc, cắm thẻ rồi quay lại.", Steps.Tone.GRAY);
        wz.primary("Đối soát với thẻ trong đầu đọc", canRec, v -> {
            if (repo == null || current == null) return;
            if (!registry.reconcile(f, repo, current.sessionId)) toast("Đang có giao dịch khác. Đợi kết quả.");
            else result();
        });
        wz.secondary("Mở Đầu đọc", v -> go(R.id.reader));
    }

    private void renderUnverified(LinearLayout p, IssueFlow f) {
        Steps.note(p, "Có một lần phát hành đã gửi cho sinh viên này nhưng ứng dụng không còn đủ dữ liệu để gửi lại "
                + "(ứng dụng bị đóng hoặc đã đăng xuất) và chưa biết mã giao dịch. Không tạo lần phát hành mới khi chưa xác minh.\n"
                + "Cắm thẻ đã dùng vào đầu đọc rồi bấm Kiểm tra.", Steps.Tone.AMBER).setGravity(Gravity.START);
        txRows(p, f);
        CardSession s = current;
        if (s != null && s.status != null) {
            LinearLayout rows = Steps.infoCard(p, 8);
            Rows.mono(rows, "CardUID", s.status.cardUid);
            Rows.add(rows, "Applet State", s.status.appletState);
            Rows.add(rows, "Backend gắn sinh viên", s.status.studentId == null ? "—" : "#" + s.status.studentId);
        }
        if (f.canReleaseAfterBlankCheck()) {
            Steps.note(p, "Thẻ đọc được là thẻ trắng. Nếu chắc chắn đây là thẻ đã dùng, thủ thư có thể bỏ khoá cục bộ. "
                    + "Backend vẫn từ chối (STUDENT_ALREADY_HAS_CARD) nếu giao dịch cũ đang giữ suất của sinh viên.", Steps.Tone.GRAY);
            wz.primary("Bỏ khoá cục bộ", true, v -> Dialogs.confirm(requireContext(), R.drawable.ic_card, true,
                    "Bỏ khoá phát hành cho sinh viên này?",
                    "Chỉ làm khi đã kiểm tra thẻ vẫn trắng. Lần phát hành mới sẽ có mã giao dịch và PUK mới.",
                    "Bỏ khoá", null, x -> { f.releaseAfterBlankCheck(); leave(); }));
            wz.secondary("Kiểm tra lại", v -> check(f));
        } else {
            wz.primary("Kiểm tra thẻ trong đầu đọc", s != null && s.status != null, v -> check(f));
            wz.secondary("Mở Đầu đọc", v -> go(R.id.reader));
        }
    }

    private void check(IssueFlow f) {
        if (current == null || current.status == null) return;
        device().refreshStatus();
        f.checkWithStatus(current.status);
        result();
    }

    private void renderFailed(LinearLayout p, IssueFlow f) {
        Result<?> e = f.lastError();
        Steps.note(p, "Phát hành không thành công — thẻ CHƯA được ghi." + (e == null ? "" : "\n" + e.message + "\nMã lỗi: " + e.code),
                Steps.Tone.RED).setGravity(Gravity.START);
        if (e != null && !e.fieldErrors.isEmpty()) {
            LinearLayout rows = Steps.infoCard(p, 8);
            for (Map.Entry<String, String> fe : e.fieldErrors.entrySet()) Rows.add(rows, fieldLabel(fe.getKey()), fe.getValue());
        }
        String sw = e == null ? null : RemoteCalls.stringDetail(e.details, "sw");
        if (sw != null) Steps.caption(p, "SW: " + sw);
        Steps.note(p, "PIN/PUK của lần này đã bị xoá. Lần phát hành mới sẽ có mã giao dịch mới và PUK mới (thủ thư lưu lại).",
                Steps.Tone.GRAY);
        wz.primary("Đóng", true, v -> leave());
        wz.secondary("Phát hành lần mới", v -> { registry.forget(f.studentId); flow = null; step(1); });
    }

    private void txRows(LinearLayout p, IssueFlow f) {
        LinearLayout rows = Steps.infoCard(p, 8);
        Rows.mono(rows, "Mã giao dịch", f.idempotencyKey);
        Rows.mono(rows, "Operation", f.operationId() > 0 ? "#" + f.operationId() : "chưa biết");
        Rows.add(rows, "Số lần gửi", String.valueOf(f.sends()));
    }

    private static String errSuffix(@Nullable Result<?> e) {
        return e == null || e.message == null ? "." : ": " + e.message;
    }

    private static String fieldLabel(String field) {
        switch (field) {
            case "fullName": return "Họ tên";
            case "classDepartment": return "Lớp / Khoa";
            case "dateOfBirth": return "Ngày sinh";
            case "studentCode": return "MSSV";
            case "expiresOn": return "Hạn thẻ";
            case "pin": return "PIN";
            case "puk": return "PUK";
            default: return field;
        }
    }

    /** Huỷ flow CHƯA gửi (xoá PIN/PUK). Flow đã gửi không bị ảnh hưởng. */
    private void cancelFlow() {
        if (pukView != null) { pukView.dispose(); pukView = null; }
        IssueFlow f = flow;
        if (f != null && f.state() == IssueFlow.State.READY) {
            f.setListener(null);
            registry.forget(f.studentId);
            flow = null;
            if (gate != null) { gate.setListener(null); gate = null; }
        }
    }

    private void leave() {
        IssueFlow f = flow;
        if (f != null && f.isFinal()) { f.setListener(null); registry.forget(f.studentId); flow = null; }
        back();
    }

    @Override
    public void onDestroyView() {
        draft.clearPin();
        wipeFirst();
        cancelFlow();
        if (flow != null) { flow.setListener(null); if (flow.isFinal()) registry.forget(flow.studentId); }
        super.onDestroyView();
    }
}
