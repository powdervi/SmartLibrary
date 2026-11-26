package com.smartlibrary.app.repository;

import com.smartlibrary.app.model.DashboardStats;
import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.model.Notice;

import java.util.List;

/** /api/transactions, /api/dashboard, /api/notifications */
public interface TransactionRepository {
    void journal(String group, String readerId, RepoCallback<List<LibraryTransaction>> cb);

    void get(String id, RepoCallback<LibraryTransaction> cb);

    void stats(RepoCallback<DashboardStats> cb);

    void notices(RepoCallback<List<Notice>> cb);

    void markNoticesRead(RepoCallback<Boolean> cb);
}
