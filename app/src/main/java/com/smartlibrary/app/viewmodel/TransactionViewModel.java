package com.smartlibrary.app.viewmodel;

import androidx.lifecycle.MutableLiveData;

import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.model.Notice;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.repository.RepositoryProvider;

import java.util.List;

public class TransactionViewModel extends BaseViewModel {
    public final MutableLiveData<Result<List<LibraryTransaction>>> journal = new MutableLiveData<>();
    public final MutableLiveData<Result<LibraryTransaction>> tx = new MutableLiveData<>();
    public final MutableLiveData<Result<List<Notice>>> notices = new MutableLiveData<>();

    public void journal(String group, String readerId) { load(journal, cb -> RepositoryProvider.transactions().journal(group, readerId, cb)); }

    public void get(String id) { load(tx, cb -> RepositoryProvider.transactions().get(id, cb)); }

    public void notices() { load(notices, cb -> RepositoryProvider.transactions().notices(cb)); }

    public void markAllRead() { RepositoryProvider.transactions().markNoticesRead(r -> {}); }
}
