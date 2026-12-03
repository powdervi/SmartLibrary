package com.smartlibrary.app.network;

import androidx.annotation.Nullable;

import java.nio.charset.StandardCharsets;

import okhttp3.Credentials;

/**
 * Giữ thông tin đăng nhập HTTP Basic CHỈ TRONG BỘ NHỚ của tiến trình (không ghi đĩa,
 * không SharedPreferences, không log). Tắt app hoặc đăng xuất = phải đăng nhập lại.
 * Chỉ lưu header đã mã hoá, không giữ mật khẩu dạng String riêng.
 */
public final class CredentialStore {
    private static final CredentialStore APP = new CredentialStore();

    private volatile String authorization;

    /** Kho dùng chung của ứng dụng. Test tạo instance riêng. */
    public static CredentialStore app() { return APP; }

    /** Giá trị header {@code Authorization: Basic base64(username:password)} (UTF-8). */
    public static String basic(String username, String password) {
        return Credentials.basic(username, password, StandardCharsets.UTF_8);
    }

    public void set(String authorizationHeader) { authorization = authorizationHeader; }

    @Nullable
    public String authorization() { return authorization; }

    public boolean has() { return authorization != null; }

    public void clear() { authorization = null; }

    @Override
    public String toString() { return "CredentialStore{" + (has() ? "set" : "empty") + "}"; }
}
