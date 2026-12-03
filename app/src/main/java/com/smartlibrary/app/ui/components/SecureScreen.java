package com.smartlibrary.app.ui.components;

import android.app.Activity;
import android.view.WindowManager;

import androidx.annotation.Nullable;

/**
 * Bật {@code FLAG_SECURE} khi màn hình đang hiển thị PIN/PUK/hồ sơ bảo vệ: chặn screenshot,
 * quay màn hình và ảnh xem trước trong Recents. Đếm tham chiếu để nhiều khối cùng dùng an toàn.
 */
public final class SecureScreen {
    private static int holders;

    private SecureScreen() {}

    public static synchronized void acquire(@Nullable Activity a) {
        if (a == null) return;
        if (holders++ == 0) a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }

    public static synchronized void release(@Nullable Activity a) {
        if (holders == 0) return;
        if (--holders == 0 && a != null) a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }
}
