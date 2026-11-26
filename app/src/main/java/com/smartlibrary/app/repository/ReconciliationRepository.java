package com.smartlibrary.app.repository;

import com.smartlibrary.app.model.ReconIssue;

import java.util.List;

/** /api/reconciliation */
public interface ReconciliationRepository {
    void list(RepoCallback<List<ReconIssue>> cb);

    void get(String id, RepoCallback<ReconIssue> cb);

    /** "Kiểm tra lại" — đọc lại thẻ, không tự sửa dữ liệu. */
    void recheck(String id, RepoCallback<ReconIssue> cb);

    void escalate(String id, RepoCallback<ReconIssue> cb);
}
