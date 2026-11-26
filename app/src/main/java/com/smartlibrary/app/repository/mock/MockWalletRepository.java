package com.smartlibrary.app.repository.mock;

import com.smartlibrary.app.demo.MockBackend;
import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.repository.RepoCallback;
import com.smartlibrary.app.repository.WalletRepository;

public class MockWalletRepository implements WalletRepository {
    private final MockBackend be = MockBackend.get();

    @Override
    public void topUp(String cardId, long amount, String token, RepoCallback<LibraryTransaction> cb) {
        MockExecutor.write(() -> be.topUp(cardId, amount, token), cb);
    }

    @Override
    public void payFine(String cardId, long amount, String token, RepoCallback<LibraryTransaction> cb) {
        MockExecutor.write(() -> be.payFine(cardId, amount, token), cb);
    }
}
