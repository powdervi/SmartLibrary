package com.smartlibrary.app.repository.mock;

import com.smartlibrary.app.demo.MockBackend;
import com.smartlibrary.app.model.ReconIssue;
import com.smartlibrary.app.repository.ReconciliationRepository;
import com.smartlibrary.app.repository.RepoCallback;

import java.util.List;

public class MockReconciliationRepository implements ReconciliationRepository {
    private final MockBackend be = MockBackend.get();

    @Override public void list(RepoCallback<List<ReconIssue>> cb) { MockExecutor.read(be::listIssues, cb); }

    @Override public void get(String id, RepoCallback<ReconIssue> cb) { MockExecutor.read(() -> be.getIssue(id), cb); }

    @Override public void recheck(String id, RepoCallback<ReconIssue> cb) { MockExecutor.write(() -> be.recheck(id), cb); }

    @Override public void escalate(String id, RepoCallback<ReconIssue> cb) { MockExecutor.quick(() -> be.escalate(id), cb); }
}
