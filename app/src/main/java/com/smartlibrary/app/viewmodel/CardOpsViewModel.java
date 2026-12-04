package com.smartlibrary.app.viewmodel;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.smartlibrary.app.model.Result;

/**
 * Giữ flow M3 của một màn hình (Mở khoá PUK / Sửa hồ sơ chip / Ảnh chip) qua xoay màn hình. Dữ liệu bí mật (PUK, PIN)
 * chỉ nằm trong flow từ lúc xác nhận tới khi gửi; {@link #onCleared()} ghi đè phần còn lại và bỏ ảnh khỏi bộ nhớ.
 */
public class CardOpsViewModel extends ViewModel {
    private final MutableLiveData<Long> ticks = new MutableLiveData<>(0L);
    @Nullable private UnblockFlow unblock;
    @Nullable private ProfileWriteFlow profile;
    @Nullable private PhotoWriteFlow photoWrite;
    @Nullable private PhotoReadFlow photoRead;
    /** Ảnh đã nén chờ ghi (không bí mật; JPEG ≤ 3072 B). */
    @Nullable public byte[] draftPhoto;

    private final CardWriteFlow.Listener ui = new CardWriteFlow.Listener() {
        @Override public void onChanged() { tick(); }

        @Override public void onSessionInvalid(Result<?> r) { tick(); }
    };

    public LiveData<Long> ticks() { return ticks; }

    @Nullable public UnblockFlow unblock(ReaderDeviceViewModel d) {
        if (unblock == null) unblock = d.newUnblockFlow(ui);
        return unblock;
    }

    @Nullable public ProfileWriteFlow profile(ReaderDeviceViewModel d) {
        if (profile == null) profile = d.newProfileWriteFlow(ui);
        return profile;
    }

    @Nullable public PhotoWriteFlow photoWrite(ReaderDeviceViewModel d) {
        if (photoWrite == null) photoWrite = d.newPhotoWriteFlow(ui);
        return photoWrite;
    }

    @Nullable public PhotoReadFlow photoRead(ReaderDeviceViewModel d) {
        if (photoRead == null) photoRead = d.newPhotoReadFlow(ui);
        return photoRead;
    }

    private void tick() { ticks.setValue(ticks.getValue() == null ? 1L : ticks.getValue() + 1); }

    @Override
    protected void onCleared() {
        if (unblock != null) unblock.cancel();
        if (profile != null) profile.cancel();
        if (photoWrite != null) photoWrite.cancel();
        if (photoRead != null) photoRead.clear();
        draftPhoto = null;
    }
}
