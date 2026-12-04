package com.smartlibrary.app.viewmodel;

import androidx.annotation.Nullable;

import com.smartlibrary.app.model.CardWriteResult;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.network.dto.OneShotBody;
import com.smartlibrary.app.repository.CardDataRepository;
import com.smartlibrary.app.repository.RepoCallback;
import com.smartlibrary.app.repository.remote.RemoteCalls;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Mở khoá / đặt lại PIN bằng PUK — {@code POST /card-sessions/{id}/unblock} (APDU 2C {@code [PUK:8][newLen][newPin]}).
 * Không cần PIN cũ, không có bước "xác thực PUK" riêng (Applet không có lệnh VERIFY_PUK): PUK + PIN mới gửi trong MỘT
 * lệnh. Mỗi lần gửi có thể trừ một lượt PUK (5 lượt; hết → thẻ bị huỷ) nên KHÔNG bao giờ gửi lại tự động.
 * Sau thành công Applet kết thúc phiên PIN → phải VERIFY_PIN bằng PIN mới.
 */
public final class UnblockFlow extends CardWriteFlow {
    public static final String F_PUK = "puk";
    public static final String F_NEW = "newPin";
    public static final String F_CONFIRM = "confirm";

    @Nullable private final CardDataRepository repo;
    @Nullable private char[] pendingPuk;
    @Nullable private char[] pendingPin;

    public UnblockFlow(CardSessionLifecycle life, @Nullable CardDataRepository repo) {
        super(life, repo != null, "smartlib.remoteCardUnblock", Requirement.PUK, null, "PIN mới");
        this.repo = repo;
    }

    public static Map<String, String> validate(char[] puk, char[] newPin, char[] confirm) {
        Map<String, String> e = new LinkedHashMap<>();
        if (!OneShotBody.isPuk(puk)) e.put(F_PUK, "PUK gồm đúng 8 chữ số");
        if (!OneShotBody.isPin(newPin)) e.put(F_NEW, "PIN mới gồm 4–6 chữ số");
        if (!Arrays.equals(newPin, confirm)) e.put(F_CONFIRM, "Nhập lại PIN mới không khớp");
        return e;
    }

    /** Ba mảng của người gọi LUÔN bị ghi đè. @return true nếu đã bắt đầu kiểm phiên. */
    public boolean submit(char[] puk, char[] newPin, char[] confirm) {
        try {
            if (!canSubmit() || repo == null) return false;
            Map<String, String> errors = validate(puk, newPin, confirm);
            if (!errors.isEmpty()) {
                rejectFields(errors);
                return false;
            }
            pendingPuk = puk.clone();
            pendingPin = newPin.clone();
            return start();
        } finally {
            Arrays.fill(puk, '\0');
            Arrays.fill(newPin, '\0');
            Arrays.fill(confirm, '\0');
        }
    }

    @Override
    protected void wipePending() {
        if (pendingPuk != null) Arrays.fill(pendingPuk, '\0');
        if (pendingPin != null) Arrays.fill(pendingPin, '\0');
        pendingPuk = null;
        pendingPin = null;
    }

    @Override
    protected void send(String sessionId, RepoCallback<CardWriteResult> cb) {
        char[] k = pendingPuk, p = pendingPin;
        pendingPuk = null;
        pendingPin = null;
        if (repo == null || k == null || p == null) return;
        repo.unblock(sessionId, k, p, cb); // repository ghi đè k, p
    }

    @Override
    protected boolean onSpecificError(String code, Result<CardWriteResult> r) {
        switch (code) {
            case "CARD_PUK_INCORRECT": {
                long left = RemoteCalls.longDetail(r.details, "pukTriesLeft");
                if (left >= 0) pukTriesLeft = (int) left;
                if (pukTriesLeft == 0) {
                    finish(State.CARD_INVALID, "PUK không đúng và đã hết lượt thử — thẻ bị huỷ. Cần phát hành thẻ mới.");
                } else {
                    finish(State.WRONG_SECRET, "PUK không đúng." + (pukTriesLeft > 0 ? " Còn " + pukTriesLeft + "/5 lần thử PUK." : "")
                            + " PIN không đổi. Sai hết lượt thẻ sẽ bị huỷ vĩnh viễn — kiểm tra kỹ phiếu PUK.");
                }
                return true;
            }
            case "CARD_PIN_BLOCKED":
                // Với UNBLOCK, PIN bị khoá là điều kiện bình thường; Backend không nên trả mã này.
                finish(State.REJECTED, r.message);
                return true;
            default:
                return false;
        }
    }

    boolean holdsSecretForTest() { return pendingPuk != null || pendingPin != null; }
}
