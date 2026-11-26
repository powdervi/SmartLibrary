package com.smartlibrary.app.viewmodel;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.smartlibrary.app.model.LibraryTransaction;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.repository.RepoCallback;
import com.smartlibrary.app.utils.Event;

/** Tiện ích chung: chuyển callback repository thành LiveData, quản lý trạng thái bận. */
public abstract class BaseViewModel extends ViewModel {
    public interface Call<T> { void run(RepoCallback<T> cb); }

    protected final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    /** Kết quả giao dịch ghi (dùng một lần → biên lai / thông báo lỗi). */
    protected final MutableLiveData<Event<Result<LibraryTransaction>>> op = new MutableLiveData<>();

    private final MutableLiveData<Event<Result<String>>> pin = new MutableLiveData<>();

    public LiveData<Boolean> busy() { return busy; }

    /** Kết quả xác thực PIN tại bàn phím trong wizard (mã phiên dùng một lần). */
    public LiveData<Event<Result<String>>> pinResult() { return pin; }

    public void verifyPin(String cardId, String code) {
        action(pin, cb -> com.smartlibrary.app.repository.RepositoryProvider.cards().verifyPin(cardId, code, cb));
    }

    public LiveData<Event<Result<LibraryTransaction>>> op() { return op; }

    protected <T> void load(MutableLiveData<Result<T>> target, Call<T> call) {
        call.run(target::setValue);
    }

    protected void write(Call<LibraryTransaction> call) {
        busy.setValue(true);
        call.run(r -> {
            busy.setValue(false);
            op.setValue(new Event<>(r));
        });
    }

    protected <T> void action(MutableLiveData<Event<Result<T>>> target, Call<T> call) {
        busy.setValue(true);
        call.run(r -> {
            busy.setValue(false);
            target.setValue(new Event<>(r));
        });
    }
}
