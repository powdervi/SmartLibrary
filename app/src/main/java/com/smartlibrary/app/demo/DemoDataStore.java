package com.smartlibrary.app.demo;

import android.os.Looper;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.smartlibrary.app.model.Book;
import com.smartlibrary.app.model.BookCopy;
import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.model.Loan;
import com.smartlibrary.app.model.Notice;
import com.smartlibrary.app.model.Reader;
import com.smartlibrary.app.model.ReconIssue;
import com.smartlibrary.app.model.SmartCard;
import com.smartlibrary.app.model.UserAccount;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Kho dữ liệu demo dùng chung (mô phỏng MySQL + VirtualCardManager).
 * Mọi màn hình đọc qua repository → MockBackend → kho này, nên trạng thái luôn nhất quán
 * khi chuyển màn hình hoặc đổi vai trò.
 */
public final class DemoDataStore {
    private static DemoDataStore instance;

    public final Map<String, UserAccount> accounts = new LinkedHashMap<>();
    public final Map<String, Reader> readers = new LinkedHashMap<>();
    public final Map<String, SmartCard> cards = new LinkedHashMap<>();
    public final Map<String, Book> books = new LinkedHashMap<>();
    public final Map<String, BookCopy> copies = new LinkedHashMap<>();
    public final Map<String, Loan> loans = new LinkedHashMap<>();
    /** Nhật ký giao dịch, mới nhất ở đầu. */
    public final List<LibraryTransaction> journal = new ArrayList<>();
    public final Map<String, ReconIssue> issues = new LinkedHashMap<>();
    public final List<Notice> notices = new ArrayList<>();

    /** Cấu hình demo (không lưu xuống đĩa). */
    public boolean simulateUnknownNext;
    public boolean fastNetwork;

    private int txSeq;
    private int seq;
    private final MutableLiveData<Long> version = new MutableLiveData<>(0L);

    private DemoDataStore() { DemoSeeder.seed(this); }

    public static synchronized DemoDataStore get() {
        if (instance == null) instance = new DemoDataStore();
        return instance;
    }

    public LiveData<Long> changes() { return version; }

    public void notifyChanged() {
        long next = version.getValue() == null ? 1 : version.getValue() + 1;
        if (Looper.myLooper() == Looper.getMainLooper()) version.setValue(next);
        else version.postValue(next);
    }

    public void reset() {
        accounts.clear(); readers.clear(); cards.clear(); books.clear(); copies.clear(); loans.clear();
        journal.clear(); issues.clear(); notices.clear();
        simulateUnknownNext = false;
        txSeq = 0; seq = 0;
        DemoSeeder.seed(this);
        notifyChanged();
    }

    void setTxSeq(int value) { txSeq = value; }

    public String nextTxId() { return String.format("#%04d", ++txSeq); }

    public String nextId(String prefix) { return prefix + (++seq); }
}
