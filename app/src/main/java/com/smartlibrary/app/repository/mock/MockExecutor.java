package com.smartlibrary.app.repository.mock;

import android.os.Handler;
import android.os.Looper;

import com.smartlibrary.app.demo.DemoDataStore;
import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.repository.RepoCallback;

import java.util.function.Supplier;

/**
 * Mô phỏng độ trễ mạng. Thao tác được thực hiện SAU độ trễ, nên giao dịch chỉ được
 * đánh dấu thành công khi "Backend" đã xử lý xong.
 */
public final class MockExecutor {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private MockExecutor() {}

    public static <T> void read(Supplier<Result<T>> work, RepoCallback<T> cb) {
        run(DemoDataStore.get().fastNetwork ? 120 : 380, work, cb);
    }

    public static <T> void write(Supplier<Result<T>> work, RepoCallback<T> cb) {
        run(DemoDataStore.get().fastNetwork ? 450 : 1400, work, cb);
    }

    public static <T> void quick(Supplier<Result<T>> work, RepoCallback<T> cb) {
        run(DemoDataStore.get().fastNetwork ? 150 : 550, work, cb);
    }

    private static <T> void run(long delay, Supplier<Result<T>> work, RepoCallback<T> cb) {
        MAIN.postDelayed(() -> {
            Result<T> r;
            try {
                r = work.get();
            } catch (RuntimeException e) {
                r = Result.fail("ERROR", "Lỗi máy chủ mô phỏng: " + e.getMessage());
            }
            if (cb != null) cb.onResult(r);
        }, delay);
    }
}
