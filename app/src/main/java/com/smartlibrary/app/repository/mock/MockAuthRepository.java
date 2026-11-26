package com.smartlibrary.app.repository.mock;

import com.smartlibrary.app.demo.MockBackend;
import com.smartlibrary.app.model.Role;
import com.smartlibrary.app.model.UserAccount;
import com.smartlibrary.app.repository.AuthRepository;
import com.smartlibrary.app.repository.RepoCallback;
import com.smartlibrary.app.utils.SessionManager;

/** Xác thực demo — tách biệt hoàn toàn với xác thực thật sau này. */
public class MockAuthRepository implements AuthRepository {
    @Override
    public void login(String loginId, String password, Role role, RepoCallback<UserAccount> cb) {
        MockExecutor.quick(() -> MockBackend.get().login(loginId, password, role), r -> {
            if (r.isOk()) SessionManager.get().start(r.data);
            cb.onResult(r);
        });
    }

    @Override
    public void logout() { SessionManager.get().end(); }
}
