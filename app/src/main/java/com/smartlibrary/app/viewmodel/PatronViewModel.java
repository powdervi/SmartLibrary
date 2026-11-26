package com.smartlibrary.app.viewmodel;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.smartlibrary.app.model.Loan;
import com.smartlibrary.app.model.Reader;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.repository.RepositoryProvider;
import com.smartlibrary.app.utils.Event;

import java.util.List;

public class PatronViewModel extends BaseViewModel {
    public final MutableLiveData<Result<List<Reader>>> readers = new MutableLiveData<>();
    public final MutableLiveData<Result<Reader>> reader = new MutableLiveData<>();
    public final MutableLiveData<Result<SmartCard>> card = new MutableLiveData<>();
    public final MutableLiveData<Result<List<Loan>>> loans = new MutableLiveData<>();
    private final MutableLiveData<Event<Result<Reader>>> saved = new MutableLiveData<>();

    public LiveData<Event<Result<Reader>>> saved() { return saved; }

    public void list(String q, String filter) { load(readers, cb -> RepositoryProvider.readers().list(q, filter, cb)); }

    public void get(String id) {
        load(reader, cb -> RepositoryProvider.readers().get(id, cb));
        load(card, cb -> RepositoryProvider.cards().ofReader(id, cb));
        load(loans, cb -> RepositoryProvider.loans().loansOfReader(id, true, cb));
    }

    public void save(Reader r) { action(saved, cb -> RepositoryProvider.readers().save(r, cb)); }
}
