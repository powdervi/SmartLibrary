package com.smartlibrary.app.repository;

import com.smartlibrary.app.model.Result;

/** Callback bất đồng bộ trên main thread — giống Retrofit Callback. */
public interface RepoCallback<T> {
    void onResult(Result<T> result);
}
