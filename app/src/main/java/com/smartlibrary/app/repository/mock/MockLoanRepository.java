package com.smartlibrary.app.repository.mock;

import com.smartlibrary.app.demo.MockBackend;
import com.smartlibrary.app.model.Eligibility;
import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.model.Loan;
import com.smartlibrary.app.model.ReturnQuote;
import com.smartlibrary.app.repository.LoanRepository;
import com.smartlibrary.app.repository.RepoCallback;

import java.util.List;

public class MockLoanRepository implements LoanRepository {
    private final MockBackend be = MockBackend.get();

    @Override public void activeLoans(String f, RepoCallback<List<Loan>> cb) { MockExecutor.read(() -> be.listActiveLoans(f), cb); }

    @Override public void loansOfReader(String id, boolean a, RepoCallback<List<Loan>> cb) { MockExecutor.read(() -> be.loansOfReader(id, a), cb); }

    @Override public void loansOfCard(String id, RepoCallback<List<Loan>> cb) { MockExecutor.read(() -> be.loansOfCard(id), cb); }

    @Override public void get(String id, RepoCallback<Loan> cb) { MockExecutor.read(() -> be.getLoan(id), cb); }

    @Override public void eligibility(String id, RepoCallback<Eligibility> cb) { MockExecutor.read(() -> be.checkEligibility(id), cb); }

    @Override
    public void borrow(String cardId, String copyId, String token, RepoCallback<LibraryTransaction> cb) {
        MockExecutor.write(() -> be.borrow(cardId, copyId, token), cb);
    }

    @Override public void quoteReturn(String loanId, RepoCallback<ReturnQuote> cb) { MockExecutor.read(() -> be.quoteReturn(loanId), cb); }

    @Override
    public void returnBook(String cardId, String loanId, String token, RepoCallback<LibraryTransaction> cb) {
        MockExecutor.write(() -> be.returnBook(cardId, loanId, token), cb);
    }
}
