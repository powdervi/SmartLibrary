package com.smartlibrary.app.utils;

import com.smartlibrary.app.model.Role;
import com.smartlibrary.app.model.UserAccount;

/**
 * Phiên đăng nhập trong bộ nhớ. Không lưu xuống đĩa, không chứa mật khẩu
 * (credentials HTTP Basic nằm riêng trong {@code network.CredentialStore}).
 */
public final class SessionManager {
    /** Nhận thông báo khi Backend từ chối phiên (401) để UI đưa về màn đăng nhập. */
    public interface ExpiryListener { void onSessionExpired(); }

    private static final SessionManager INSTANCE = new SessionManager();
    private volatile UserAccount user;
    private volatile ExpiryListener expiryListener;

    private SessionManager() {}

    public static SessionManager get() { return INSTANCE; }

    public void start(UserAccount u) { user = u; }

    /** Đăng xuất: xoá cả PIN/PUK của các lần phát hành đang giữ trong RAM. */
    public void end() { user = null; com.smartlibrary.app.viewmodel.IssueRegistry.get().wipeSecrets(); }

    /** Phiên bị Backend từ chối (ví dụ tài khoản vừa bị khóa): xóa phiên và báo cho UI. */
    public void expire() {
        boolean had = user != null;
        user = null;
        com.smartlibrary.app.viewmodel.IssueRegistry.get().wipeSecrets();
        ExpiryListener l = expiryListener;
        if (had && l != null) l.onSessionExpired();
    }

    public void setExpiryListener(ExpiryListener l) { expiryListener = l; }

    public UserAccount user() { return user; }

    public boolean isAdmin() { UserAccount u = user; return u != null && u.role == Role.ADMIN; }

    public boolean isStudent() { UserAccount u = user; return u != null && u.role == Role.USER; }

    public String readerId() { UserAccount u = user; return u == null ? null : u.readerId; }
}
