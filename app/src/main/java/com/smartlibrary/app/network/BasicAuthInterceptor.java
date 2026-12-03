package com.smartlibrary.app.network;

import java.io.IOException;

import okhttp3.HttpUrl;
import okhttp3.Interceptor;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Gắn {@code Authorization: Basic ...} của phiên hiện tại vào request — chỉ khi request đi tới
 * đúng Backend đã cấu hình (cùng scheme + host + port). Không bao giờ gửi credentials ra domain khác.
 * Request đã tự mang header Authorization (ví dụ lời gọi đăng nhập) được giữ nguyên.
 * Sau khi đăng xuất ({@link CredentialStore#clear()}), request không còn header.
 */
public final class BasicAuthInterceptor implements Interceptor {
    private final HttpUrl backend;
    private final CredentialStore store;

    public BasicAuthInterceptor(HttpUrl backend, CredentialStore store) {
        this.backend = backend;
        this.store = store;
    }

    @Override
    public Response intercept(Chain chain) throws IOException {
        Request req = chain.request();
        String auth = store.authorization();
        if (auth == null || req.header("Authorization") != null || !sameOrigin(req.url())) {
            return chain.proceed(req);
        }
        return chain.proceed(req.newBuilder().header("Authorization", auth).build());
    }

    boolean sameOrigin(HttpUrl url) {
        return url.scheme().equals(backend.scheme())
                && url.host().equalsIgnoreCase(backend.host())
                && url.port() == backend.port();
    }
}
