package com.smartlibrary.app.repository;

import com.smartlibrary.app.network.ApiClient;
import com.smartlibrary.app.network.CredentialStore;
import com.smartlibrary.app.repository.remote.RemoteAuthRepository;
import com.smartlibrary.app.repository.remote.RemoteCardSessionRepository;
import com.smartlibrary.app.repository.remote.RemoteCalls;
import com.smartlibrary.app.repository.remote.RemoteStudentRepository;
import com.smartlibrary.app.utils.SessionManager;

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
 * Service locator: chọn triển khai mock hoặc Retrofit THEO MODULE.
 * Auth + Sinh viên: REST khi ApiConfig.REMOTE_AUTH / REMOTE_STUDENTS (Phase 1).
 * Đầu đọc ảo (Card Session, trước VERIFY_PIN): REST khi ApiConfig.REMOTE_CARD_SESSION (M1).
 * Sách, Thẻ, Mượn/Trả, Ví, Giao dịch, Đối soát: vẫn Mock (Chế độ mô phỏng) — không phải dữ liệu Backend.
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

    /** Auth thật (HTTP Basic, GET /api/v1/auth/me) khi ApiConfig.REMOTE_AUTH. */
    public static synchronized AuthRepository auth() {
        if (auth == null) {
            auth = ApiConfig.REMOTE_AUTH
                    ? new RemoteAuthRepository(ApiClient.service(), CredentialStore.app(), SessionManager.get())
                    : new MockAuthRepository();
        }
        return auth;
    }

    /** Hồ sơ sinh viên thật (/api/v1/students) khi ApiConfig.REMOTE_STUDENTS. */
    public static synchronized ReaderRepository readers() {
        if (readers == null) {
            readers = ApiConfig.REMOTE_STUDENTS
                    ? new RemoteStudentRepository(ApiClient.service(), new RemoteCalls(RepositoryProvider::onSessionRejected))
                    : new MockReaderRepository();
        }
        return readers;
    }

    private static CardSessionRepository cardSessions;

    /** Card Session thật; null khi Chế độ Demo (đầu đọc mô phỏng dùng cards() mock). */
    public static synchronized CardSessionRepository cardSessions() {
        if (!ApiConfig.REMOTE_CARD_SESSION) return null;
        if (cardSessions == null) {
            cardSessions = new RemoteCardSessionRepository(ApiClient.service(),
                    new RemoteCalls(RepositoryProvider::onSessionRejected), CredentialStore.app());
        }
        return cardSessions;
    }

    public static boolean isRemoteCardSession() { return ApiConfig.REMOTE_CARD_SESSION; }

    private static CardPinRepository cardPin;

    /**
     * M2 DRAFT §3–4 (Backend 9c5f591) — VERIFY_PIN/GET_INFO trên Card Session. Cờ {@code smartlib.remoteCardPin}
     * (cần Card Session Remote). null → UI hiển thị "chờ API Backend M2" và không gửi request nào.
     */
    @androidx.annotation.Nullable
    public static synchronized CardPinRepository cardPin() {
        if (!ApiConfig.REMOTE_CARD_PIN) return null;
        if (cardPin == null) {
            cardPin = new com.smartlibrary.app.repository.remote.RemoteCardPinRepository(ApiClient.service(),
                    new RemoteCalls(RepositoryProvider::onSessionRejected));
        }
        return cardPin;
    }

    /**
     * M3-PIN-B1 — CHANGE_PIN trên Card Session (Backend 993c3bf), cờ {@code smartlib.remoteCardPinChange}. Remote LUÔN
     * là REST thật ({@code RemoteCardPinRepository}); null → Remote không có Đổi PIN (KHÔNG rơi về MockCardRepository).
     */
    @androidx.annotation.Nullable
    public static synchronized CardPinChangeRepository cardPinChange() {
        if (!ApiConfig.REMOTE_CARD_PIN_CHANGE) return null;
        CardPinRepository r = cardPin();
        return r instanceof CardPinChangeRepository ? (CardPinChangeRepository) r : null;
    }

    private static CardDataRepository cardData;

    private static synchronized CardDataRepository cardData() {
        if (cardData == null) {
            cardData = new com.smartlibrary.app.repository.remote.RemoteCardDataRepository(ApiClient.service(),
                    new RemoteCalls(RepositoryProvider::onSessionRejected));
        }
        return cardData;
    }

    /** M3 FINAL — UNBLOCK bằng PUK (cờ {@code smartlib.remoteCardUnblock}). null → Remote không có mở khoá (KHÔNG rơi về mock). */
    @androidx.annotation.Nullable
    public static synchronized CardDataRepository cardUnblock() { return ApiConfig.REMOTE_CARD_UNBLOCK ? cardData() : null; }

    /** M3 FINAL — SET_INFO (cờ {@code smartlib.remoteCardProfile}). */
    @androidx.annotation.Nullable
    public static synchronized CardDataRepository cardProfileWrite() { return ApiConfig.REMOTE_CARD_PROFILE ? cardData() : null; }

    /** M3 FINAL — SET_PHOTO/GET_PHOTO (cờ {@code smartlib.remoteCardPhoto}). */
    @androidx.annotation.Nullable
    public static synchronized CardDataRepository cardPhoto() { return ApiConfig.REMOTE_CARD_PHOTO ? cardData() : null; }

    private static CardIssueRepository cardIssue;

    /**
     * M2 v1.0 APPROVED §1–2 (Backend 6ca55a2) — ISSUE_CARD + reconcile. Cờ {@code smartlib.remoteCardIssue}
     * (cần Card Session Remote). null → nút phát hành bị khoá ở Remote.
     */
    @androidx.annotation.Nullable
    public static synchronized CardIssueRepository cardIssue() {
        if (!ApiConfig.REMOTE_CARD_ISSUE) return null;
        if (cardIssue == null) {
            cardIssue = new com.smartlibrary.app.repository.remote.RemoteCardIssueRepository(ApiClient.service(),
                    new RemoteCalls(RepositoryProvider::onSessionRejected));
        }
        return cardIssue;
    }

    private static UserAccountRepository userAccounts;

    /**
     * Cấp tài khoản STUDENT qua {@code POST /api/v1/users} (cờ {@code smartlib.remoteUsers}, cần Sinh viên Remote).
     * null → không có chức năng cấp tài khoản (Chế độ Demo không giả lập tài khoản).
     */
    @androidx.annotation.Nullable
    public static synchronized UserAccountRepository userAccounts() {
        if (!ApiConfig.REMOTE_USERS) return null;
        if (userAccounts == null) {
            userAccounts = new com.smartlibrary.app.repository.remote.RemoteUserAccountRepository(ApiClient.service(),
                    new RemoteCalls(RepositoryProvider::onSessionRejected));
        }
        return userAccounts;
    }

    private static ReaderRepository demoReaders;

    /**
     * Bạn đọc của bộ dữ liệu mô phỏng — CHỈ cho các luồng còn mock (Phát hành thẻ…) để không ghép
     * thẻ/khoản mượn giả với hồ sơ thật. Không dùng cho màn Bạn đọc/Hồ sơ.
     */
    public static synchronized ReaderRepository demoReaders() {
        if (demoReaders == null) demoReaders = ApiConfig.REMOTE_STUDENTS ? new MockReaderRepository() : readers();
        return demoReaders;
    }

    /** Backend trả 401 cho phiên đang dùng (tài khoản bị khóa, đổi mật khẩu…): xóa credentials + phiên. */
    private static void onSessionRejected() {
        CredentialStore.app().clear();
        SessionManager.get().expire();
    }

    public static boolean isRemoteAuth() { return ApiConfig.REMOTE_AUTH; }

    public static boolean isRemoteStudents() { return ApiConfig.REMOTE_STUDENTS; }

    /** true = module Sinh viên chạy REST nhưng Thẻ/Mượn/Ví… vẫn mô phỏng → phải ghi nhãn. */
    public static boolean isMixedMode() { return ApiConfig.REMOTE_AUTH; }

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
