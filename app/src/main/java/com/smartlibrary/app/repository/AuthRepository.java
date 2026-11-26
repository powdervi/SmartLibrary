package com.smartlibrary.app.repository;

import com.smartlibrary.app.model.Role;
import com.smartlibrary.app.model.UserAccount;

/** POST /api/auth/login, POST /api/auth/logout */
public interface AuthRepository {
    void login(String loginId, String password, Role role, RepoCallback<UserAccount> cb);

    void logout();
}
