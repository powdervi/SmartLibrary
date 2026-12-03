package com.smartlibrary.app.viewmodel;

import com.smartlibrary.app.model.CardSession;
import com.smartlibrary.app.model.ChipStatus;
import com.smartlibrary.app.model.Reader;

import java.security.SecureRandom;

/** Truy cập package-private của {@link IssueFlow} cho test ở package khác (MockWebServer). */
public final class IssueFlowTestAccess {
    private IssueFlowTestAccess() {}

    /** Flow đã xác nhận PUK, sẵn sàng gửi (store trong RAM). */
    public static IssueFlow readyFlow(long studentId) { return readyFlow(studentId, "sid-1"); }

    /** Flow READY (PUK đã xác nhận) gắn với phiên {@code sessionId} lúc tạo. */
    public static IssueFlow readyFlow(long studentId, String sessionId) {
        IssueCardDraft d = new IssueCardDraft(() -> IssueCardDraftTest.NOW);
        Reader r = IssueCardDraftTest.student("PCSC-TEST-01", "Sinh viên thử", "PCSC QA", "2004-12-03");
        r.id = String.valueOf(studentId);
        d.setStudent(r);
        CardSession blank = IssueCardDraftTest.session(ChipStatus.BLANK);
        d.setSession(new CardSession(sessionId, blank.readerName, blank.connectionStatus, null, blank.status));
        d.setExpiresOn("2030-12-31");
        d.setPin("908172".toCharArray());
        d.setPinConfirm("908172".toCharArray());
        IssueFlow f = new IssueFlow(d.build(), new PendingIssueStore.Memory(), new SecureRandom());
        d.clearPin();
        f.acknowledgePuk();
        return f;
    }
}
