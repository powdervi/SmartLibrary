package com.smartlibrary.app.repository;

import com.smartlibrary.app.model.LibraryTransaction;

/** /api/wallet/top-up, /api/wallet/pay-fine — hai giao dịch tách biệt. */
public interface WalletRepository {
    void topUp(String cardId, long amount, String pinToken, RepoCallback<LibraryTransaction> cb);

    void payFine(String cardId, long amount, String pinToken, RepoCallback<LibraryTransaction> cb);
}
