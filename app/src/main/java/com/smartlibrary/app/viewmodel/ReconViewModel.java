package com.smartlibrary.app.viewmodel;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.smartlibrary.app.model.ReconIssue;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.repository.RepositoryProvider;
import com.smartlibrary.app.utils.Event;

import java.util.List;

public class ReconViewModel extends BaseViewModel {
    public final MutableLiveData<Result<List<ReconIssue>>> issues = new MutableLiveData<>();
    public final MutableLiveData<Result<ReconIssue>> issue = new MutableLiveData<>();
    private final MutableLiveData<Event<Result<ReconIssue>>> checked = new MutableLiveData<>();

    public LiveData<Event<Result<ReconIssue>>> checked() { return checked; }

    public void list() { load(issues, cb -> RepositoryProvider.reconciliation().list(cb)); }

    public void get(String id) { load(issue, cb -> RepositoryProvider.reconciliation().get(id, cb)); }

    public void recheck(String id) { action(checked, cb -> RepositoryProvider.reconciliation().recheck(id, cb)); }

    public void escalate(String id) { action(checked, cb -> RepositoryProvider.reconciliation().escalate(id, cb)); }
}
