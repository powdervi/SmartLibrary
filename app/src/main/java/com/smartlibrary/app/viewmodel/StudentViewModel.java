package com.smartlibrary.app.viewmodel;

import androidx.lifecycle.MutableLiveData;

import com.smartlibrary.app.model.Book;
import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.model.Loan;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.repository.RepositoryProvider;
import com.smartlibrary.app.utils.SessionManager;

import java.util.List;

/**
 * Dữ liệu của chính sinh viên đang đăng nhập — luôn lọc theo readerId của phiên,
 * nên sinh viên không thể xem dữ liệu người khác.
 */
public class StudentViewModel extends BaseViewModel {
    public final MutableLiveData<Result<SmartCard>> card = new MutableLiveData<>();
    public final MutableLiveData<Result<List<Loan>>> active = new MutableLiveData<>();
    public final MutableLiveData<Result<List<Loan>>> history = new MutableLiveData<>();
    public final MutableLiveData<Result<List<LibraryTransaction>>> txs = new MutableLiveData<>();
    public final MutableLiveData<Result<List<Book>>> books = new MutableLiveData<>();

    private String me() { return SessionManager.get().readerId(); }

    public void refresh() {
        String id = me();
        if (id == null) return;
        load(card, cb -> RepositoryProvider.cards().ofReader(id, cb));
        load(active, cb -> RepositoryProvider.loans().loansOfReader(id, true, cb));
        load(history, cb -> RepositoryProvider.loans().loansOfReader(id, false, cb));
        load(txs, cb -> RepositoryProvider.transactions().journal("all", id, cb));
    }

    public void books(String q, String cat) { load(books, cb -> RepositoryProvider.books().list(q, cat, cb)); }
}
