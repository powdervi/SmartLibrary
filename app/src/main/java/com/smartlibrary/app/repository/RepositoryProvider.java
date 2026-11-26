package com.smartlibrary.app.repository;

import androidx.lifecycle.LiveData;

import com.smartlibrary.app.demo.DemoDataStore;
import com.smartlibrary.app.network.ApiConfig;
import com.smartlibrary.app.repository.mock.MockAuthRepository;
import com.smartlibrary.app.repository.mock.MockBookRepository;
import com.smartlibrary.app.repository.mock.MockCardRepository;
import com.smartlibrary.app.repository.mock.MockLoanRepository;
import com.smartlibrary.app.repository.mock.MockReaderRepository;
import com.smartlibrary.app.repository.mock.MockReconciliationRepository;
import com.smartlibrary.app.repository.mock.MockTransactionRepository;
import com.smartlibrary.app.repository.mock.MockWalletRepository;
import com.smartlibrary.app.repository.remote.RemoteBookRepository;

/**
 * Service locator: chọn triển khai mock hoặc Retrofit. Đổi ApiConfig.USE_MOCK = false
 * và bổ sung các Remote*Repository khi Backend Spring Boot sẵn sàng.
 */
public final class RepositoryProvider {
    private static AuthRepository auth;
    private static ReaderRepository readers;
    private static BookRepository books;
    private static LoanRepository loans;
    private static CardRepository cards;
    private static WalletRepository wallet;
    private static TransactionRepository transactions;
    private static ReconciliationRepository recon;

    private RepositoryProvider() {}

    public static synchronized AuthRepository auth() { if (auth == null) auth = new MockAuthRepository(); return auth; }

    public static synchronized ReaderRepository readers() { if (readers == null) readers = new MockReaderRepository(); return readers; }

    public static synchronized BookRepository books() {
        if (books == null) books = ApiConfig.USE_MOCK ? new MockBookRepository() : new RemoteBookRepository();
        return books;
    }

    public static synchronized LoanRepository loans() { if (loans == null) loans = new MockLoanRepository(); return loans; }

    public static synchronized CardRepository cards() { if (cards == null) cards = new MockCardRepository(); return cards; }

    public static synchronized WalletRepository wallet() { if (wallet == null) wallet = new MockWalletRepository(); return wallet; }

    public static synchronized TransactionRepository transactions() {
        if (transactions == null) transactions = new MockTransactionRepository();
        return transactions;
    }

    public static synchronized ReconciliationRepository reconciliation() {
        if (recon == null) recon = new MockReconciliationRepository();
        return recon;
    }

    /** Tín hiệu "dữ liệu Backend đã thay đổi" (thực tế: push/polling). */
    public static LiveData<Long> dataChanges() { return DemoDataStore.get().changes(); }

    // ---- Điều khiển Chế độ Demo ----
    public static void resetDemoData() { DemoDataStore.get().reset(); }

    public static boolean isSimulateUnknown() { return DemoDataStore.get().simulateUnknownNext; }

    public static void setSimulateUnknown(boolean on) { DemoDataStore.get().simulateUnknownNext = on; }

    public static boolean isFastNetwork() { return DemoDataStore.get().fastNetwork; }

    public static void setFastNetwork(boolean on) { DemoDataStore.get().fastNetwork = on; }
}
