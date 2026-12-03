package com.smartlibrary.app.viewmodel;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.smartlibrary.app.model.CardSession;
import com.smartlibrary.app.model.ChipStatus;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.VirtualReader;
import com.smartlibrary.app.repository.CardSessionRepository;
import com.smartlibrary.app.repository.RepoCallback;

import org.junit.Test;

import java.util.Collections;
import java.util.List;

/**
 * BUG-2 (M2B.4) regression: màn "Phát hành thành công" chỉ được kích tối đa MỘT refreshStatus cho mỗi flow
 * thành công, dù observer vẽ lại màn hình sau mỗi thay đổi của phiên. Unit test thuần; repository giả trả kết quả
 * NGAY (đồng bộ) để tái hiện đúng vòng observer → render → refresh → observer… như trên Emulator.
 */
public class AfterIssueRefreshTest {
    private static final String SID = "dc414fd8-5111-4f70-bb99-00cedc4fa6a9";
    private static final int CAP = 200;

    /** Card Session giả: GET status trả ngay ACTIVE (như sau ISSUE thật). */
    static final class InstantRepo implements CardSessionRepository {
        int gets;

        @Override public void readers(RepoCallback<List<VirtualReader>> cb) { cb.onResult(Result.ok(Collections.emptyList())); }

        @Override public void open(String readerName, RepoCallback<CardSession> cb) {
            cb.onResult(Result.ok(new CardSession(SID, readerName, "CONNECTED", null,
                    new ChipStatus("0000000000000000", ChipStatus.BLANK, 3, 5, "2026-12-03T14:34:24Z", null, null))));
        }

        @Override public void status(String sessionId, RepoCallback<ChipStatus> cb) {
            gets++;
            if (gets > CAP) return; // chặn vòng lặp trong test đối chứng
            cb.onResult(Result.ok(new ChipStatus("63919D6BCCF77C08", ChipStatus.ACTIVE, 3, 5, "2026-12-03T14:36:11Z", 1L, 4L)));
        }

        @Override public void close(String sessionId, RepoCallback<Void> cb) { cb.onResult(Result.ok(null)); }
    }

    private static IssueFlow succeededFlow() {
        IssueFlow f = IssueFlowTestAccess.readyFlow(4L, SID);
        IssueFlowTest.FakeRepo issues = new IssueFlowTest.FakeRepo();
        assertTrue(f.send(issues));
        issues.answer(Result.ok(IssueFlowTest.issued("SUCCEEDED", false)));
        assertEquals(IssueFlow.State.SUCCEEDED, f.state());
        return f;
    }

    /** Mô phỏng fragment: observer(remoteSession) → result() → renderSuccess() → (guard?) refreshStatus(). */
    private static int runResultScreen(boolean guarded) {
        InstantRepo repo = new InstantRepo();
        CardSessionLifecycle life = new CardSessionLifecycle(repo);
        IssueFlow flow = succeededFlow();
        AfterIssueRefresh guard = new AfterIssueRefresh();
        final boolean[] onResultScreen = {false};
        Runnable renderSuccess = () -> {
            if (guarded) { if (guard.shouldRefresh(flow)) life.refresh(); }
            else life.refresh(); // mã trước sửa lỗi
        };
        life.setListener(new CardSessionLifecycle.Listener() {
            @Override public void onChanged() { if (onResultScreen[0] && !flow.isBusy()) renderSuccess.run(); }

            @Override public void onNotice(String message) {}
        });
        assertTrue(life.open("JAVACOS Virtual Contact Reader 0"));
        onResultScreen[0] = true;
        renderSuccess.run(); // send() → result() lần đầu
        // Vẽ lại thêm nhiều lần (xoay màn hình, quay lại tab, LiveData phát lại…) — mỗi lần vẫn qua guard.
        for (int i = 0; i < 20 && repo.gets <= CAP; i++) renderSuccess.run();
        return repo.gets;
    }

    @Test
    public void guarded_successScreen_triggersExactlyOneRefresh() {
        assertEquals(1, runResultScreen(true));
    }

    @Test
    public void unguarded_successScreen_loops_controlReproducesBug2() {
        assertTrue("mã cũ phải lặp (đối chứng BUG-2)", runResultScreen(false) > CAP);
    }

    @Test
    public void guard_isPerFlow_andOnlyForSucceeded() {
        AfterIssueRefresh g = new AfterIssueRefresh();
        IssueFlow ready = IssueFlowTestAccess.readyFlow(4L, SID);
        assertFalse(g.shouldRefresh(null));
        assertFalse(g.shouldRefresh(ready)); // chưa thành công
        IssueFlow a = succeededFlow();
        assertTrue(g.shouldRefresh(a));
        assertFalse(g.shouldRefresh(a));
        assertFalse(g.shouldRefresh(a));
        IssueFlow b = succeededFlow(); // lần phát hành khác (thẻ khác) → được đọc lại một lần
        assertTrue(g.shouldRefresh(b));
        assertFalse(g.shouldRefresh(b));
    }
}
