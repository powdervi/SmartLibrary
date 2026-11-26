package com.smartlibrary.app.viewmodel;

import androidx.lifecycle.MutableLiveData;

import com.smartlibrary.app.model.Eligibility;
import com.smartlibrary.app.model.Loan;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.ReturnQuote;
import com.smartlibrary.app.repository.LoanRepository;
import com.smartlibrary.app.repository.RepositoryProvider;

import java.util.List;

/** Lưu thông: mượn, trả, lượt mượn. */
public class LoanViewModel extends BaseViewModel {
    private final LoanRepository repo = RepositoryProvider.loans();
    public final MutableLiveData<Result<List<Loan>>> loans = new MutableLiveData<>();
    public final MutableLiveData<Result<Loan>> loan = new MutableLiveData<>();
    public final MutableLiveData<Result<Eligibility>> eligibility = new MutableLiveData<>();
    public final MutableLiveData<Result<ReturnQuote>> quote = new MutableLiveData<>();

    public void active(String filter) { load(loans, cb -> repo.activeLoans(filter, cb)); }

    public void ofCard(String cardId) { load(loans, cb -> repo.loansOfCard(cardId, cb)); }

    public void ofReader(String readerId, boolean active) { load(loans, cb -> repo.loansOfReader(readerId, active, cb)); }

    public void get(String id) { load(loan, cb -> repo.get(id, cb)); }

    public void checkEligibility(String cardId) {
        eligibility.setValue(null);
        load(eligibility, cb -> repo.eligibility(cardId, cb));
    }

    public void quote(String loanId) { load(quote, cb -> repo.quoteReturn(loanId, cb)); }

    public void borrow(String cardId, String copyId, String token) { write(cb -> repo.borrow(cardId, copyId, token, cb)); }

    public void returnBook(String cardId, String loanId, String token) { write(cb -> repo.returnBook(cardId, loanId, token, cb)); }
}
