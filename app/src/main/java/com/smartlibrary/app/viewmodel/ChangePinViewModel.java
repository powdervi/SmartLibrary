package com.smartlibrary.app.viewmodel;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.smartlibrary.app.model.Result;

/**
 * Giữ {@link ChangePinFlow} của màn Đổi PIN (Remote) qua xoay màn hình. Flow chỉ giữ PIN trong khoảng ngắn từ lúc xác
 * nhận tới khi gửi (hoặc huỷ); {@link #onCleared()} ghi đè phần còn lại.
 */
public class ChangePinViewModel extends ViewModel {
    private final MutableLiveData<Long> ticks = new MutableLiveData<>(0L);
    @Nullable private ChangePinFlow flow;

    public LiveData<Long> ticks() { return ticks; }

    @Nullable
    public ChangePinFlow flow(ReaderDeviceViewModel device) {
        if (flow == null) {
            flow = device.newChangePinFlow(new ChangePinFlow.Listener() {
                @Override public void onChanged() { tick(); }

                @Override public void onSessionInvalid(Result<?> r) { tick(); }
            });
        }
        return flow;
    }

    private void tick() { ticks.setValue(ticks.getValue() == null ? 1L : ticks.getValue() + 1); }

    @Override
    protected void onCleared() {
        if (flow != null) flow.cancel();
    }
}
