package com.smartlibrary.app.utils;

import com.smartlibrary.app.model.Role;
import com.smartlibrary.app.model.UserAccount;

/** Phiên đăng nhập trong bộ nhớ (demo). Không lưu xuống đĩa. */
public final class SessionManager {
    private static final SessionManager INSTANCE = new SessionManager();
    private UserAccount user;

    private SessionManager() {}

    public static SessionManager get() { return INSTANCE; }

    public void start(UserAccount u) { user = u; }

    public void end() { user = null; }

    public UserAccount user() { return user; }

    public boolean isAdmin() { return user != null && user.role == Role.ADMIN; }

    public boolean isStudent() { return user != null && user.role == Role.USER; }

    public String readerId() { return user == null ? null : user.readerId; }
}
