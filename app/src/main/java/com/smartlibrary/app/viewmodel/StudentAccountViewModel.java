package com.smartlibrary.app.viewmodel;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.smartlibrary.app.repository.RepositoryProvider;
import com.smartlibrary.app.repository.UserAccountRepository;

/** Giữ {@link StudentAccountFlow} qua xoay màn hình. Không giữ mật khẩu. */
public class StudentAccountViewModel extends ViewModel {
    private final MutableLiveData<Long> ticks = new MutableLiveData<>(0L);
    @Nullable private StudentAccountFlow flow;

    public LiveData<Long> ticks() { return ticks; }

    /** null nếu chức năng không khả dụng (Chế độ Demo / cờ remoteUsers tắt) hoặc id không hợp lệ. */
    @Nullable
    public StudentAccountFlow flow(@Nullable String studentId) {
        if (flow != null) return flow;
        UserAccountRepository repo = RepositoryProvider.userAccounts();
        if (repo == null || studentId == null) return null;
        long id;
        try {
            id = Long.parseLong(studentId);
        } catch (NumberFormatException e) {
            return null;
        }
        flow = new StudentAccountFlow(id, repo, RepositoryProvider.readers());
        flow.setListener(() -> ticks.setValue(ticks.getValue() == null ? 1L : ticks.getValue() + 1));
        flow.load();
        return flow;
    }

    @Override
    protected void onCleared() {
        if (flow != null) flow.setListener(null);
    }
}
