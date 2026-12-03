package com.smartlibrary.app.viewmodel;

import androidx.annotation.Nullable;

/**
 * BUG-2 (M2B.4): màn "Phát hành thành công" đọc lại GET_STATUS ĐÚNG MỘT lần cho mỗi flow thành công.
 *
 * <p>Vòng lặp cũ: renderSuccess → refreshStatus → remoteSession phát giá trị → observer → result() → renderSuccess →
 * refreshStatus … (khoảng 2–4 request/giây). Mọi lần vẽ lại màn kết quả phải hỏi {@link #shouldRefresh}; chỉ lần đầu
 * cho mỗi flow SUCCEEDED trả true.</p>
 */
public final class AfterIssueRefresh {
    @Nullable private IssueFlow done;

    /** true đúng một lần cho mỗi flow ở trạng thái SUCCEEDED; mọi lần vẽ lại sau đó trả false. */
    public boolean shouldRefresh(@Nullable IssueFlow f) {
        if (f == null || f.state() != IssueFlow.State.SUCCEEDED || f == done) return false;
        done = f;
        return true;
    }
}
