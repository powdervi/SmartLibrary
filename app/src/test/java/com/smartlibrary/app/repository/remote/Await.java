package com.smartlibrary.app.repository.remote;

import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.repository.RepoCallback;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Chờ callback bất đồng bộ của repository trong unit test (Retrofit gọi lại trên thread OkHttp). */
final class Await<T> implements RepoCallback<T> {
    private final CountDownLatch latch = new CountDownLatch(1);
    private volatile Result<T> result;

    @Override
    public void onResult(Result<T> r) {
        result = r;
        latch.countDown();
    }

    Result<T> get() throws InterruptedException {
        if (!latch.await(10, TimeUnit.SECONDS)) throw new AssertionError("Callback không được gọi trong 10s");
        return result;
    }
}
