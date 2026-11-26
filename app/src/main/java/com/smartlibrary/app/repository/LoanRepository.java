package com.smartlibrary.app.repository;

import com.smartlibrary.app.model.Eligibility;
import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.model.Loan;
import com.smartlibrary.app.model.ReturnQuote;

import java.util.List;

/** /api/loans, /api/circulation/borrow, /api/circulation/return */
public interface LoanRepository {
    void activeLoans(String filter, RepoCallback<List<Loan>> cb);

    void loansOfReader(String readerId, boolean active, RepoCallback<List<Loan>> cb);

    void loansOfCard(String cardId, RepoCallback<List<Loan>> cb);

    void get(String id, RepoCallback<Loan> cb);

    void eligibility(String cardId, RepoCallback<Eligibility> cb);

    void borrow(String cardId, String copyId, String pinToken, RepoCallback<LibraryTransaction> cb);

    void quoteReturn(String loanId, RepoCallback<ReturnQuote> cb);

    void returnBook(String cardId, String loanId, String pinToken, RepoCallback<LibraryTransaction> cb);
}
