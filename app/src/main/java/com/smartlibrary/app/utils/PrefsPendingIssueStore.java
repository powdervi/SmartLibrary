package com.smartlibrary.app.utils;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;

import com.smartlibrary.app.viewmodel.PendingIssueStore;

/**
 * {@link PendingIssueStore} lưu bền bằng SharedPreferences riêng ({@code smartlib_pending_issue}).
 * Chỉ chứa studentId → {@code idempotencyKey|operationId}; KHÔNG chứa PIN/PUK hay dữ liệu hồ sơ.
 */
public final class PrefsPendingIssueStore implements PendingIssueStore {
    private static final String FILE = "smartlib_pending_issue";
    private final SharedPreferences prefs;

    public PrefsPendingIssueStore(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    private static String k(long studentId) { return "issue." + studentId; }

    @Override
    public void put(Entry e) { prefs.edit().putString(k(e.studentId), e.idempotencyKey + "|" + e.operationId).commit(); }

    @Nullable
    @Override
    public Entry get(long studentId) {
        String v = prefs.getString(k(studentId), null);
        if (v == null) return null;
        int i = v.lastIndexOf('|');
        if (i <= 0) return null;
        long op;
        try {
            op = Long.parseLong(v.substring(i + 1));
        } catch (NumberFormatException e) {
            op = -1;
        }
        return new Entry(studentId, v.substring(0, i), op);
    }

    @Override
    public void remove(long studentId) { prefs.edit().remove(k(studentId)).commit(); }
}
