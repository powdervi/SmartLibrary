package com.smartlibrary.app.repository.mock;

import com.smartlibrary.app.demo.MockBackend;
import com.smartlibrary.app.model.DashboardStats;
import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.model.Notice;
import com.smartlibrary.app.repository.RepoCallback;
import com.smartlibrary.app.repository.TransactionRepository;

import java.util.List;

public class MockTransactionRepository implements TransactionRepository {
    private final MockBackend be = MockBackend.get();

    @Override public void journal(String g, String readerId, RepoCallback<List<LibraryTransaction>> cb) { MockExecutor.read(() -> be.journal(g, readerId), cb); }

    @Override public void get(String id, RepoCallback<LibraryTransaction> cb) { MockExecutor.read(() -> be.getTx(id), cb); }

    @Override public void stats(RepoCallback<DashboardStats> cb) { MockExecutor.read(be::stats, cb); }

    @Override public void notices(RepoCallback<List<Notice>> cb) { MockExecutor.read(be::notices, cb); }

    @Override public void markNoticesRead(RepoCallback<Boolean> cb) { MockExecutor.read(be::markNoticesRead, cb); }
}
