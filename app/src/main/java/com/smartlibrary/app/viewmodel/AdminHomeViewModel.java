package com.smartlibrary.app.viewmodel;

import androidx.lifecycle.MutableLiveData;

import com.smartlibrary.app.model.DashboardStats;
import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.model.Loan;
import com.smartlibrary.app.model.Notice;
import com.smartlibrary.app.model.ReconIssue;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.repository.RepositoryProvider;

import java.util.List;

public class AdminHomeViewModel extends BaseViewModel {
    public final MutableLiveData<Result<DashboardStats>> stats = new MutableLiveData<>();
    public final MutableLiveData<Result<List<Loan>>> overdue = new MutableLiveData<>();
    public final MutableLiveData<Result<List<ReconIssue>>> issues = new MutableLiveData<>();
    public final MutableLiveData<Result<List<LibraryTransaction>>> recent = new MutableLiveData<>();
    public final MutableLiveData<Result<List<Notice>>> notices = new MutableLiveData<>();

    public void refresh() {
        load(stats, cb -> RepositoryProvider.transactions().stats(cb));
        load(overdue, cb -> RepositoryProvider.loans().activeLoans("overdue", cb));
        load(issues, cb -> RepositoryProvider.reconciliation().list(cb));
        load(recent, cb -> RepositoryProvider.transactions().journal("all", null, cb));
        load(notices, cb -> RepositoryProvider.transactions().notices(cb));
    }
}
