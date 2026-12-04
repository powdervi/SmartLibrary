package com.smartlibrary.app.repository.remote;

import com.smartlibrary.app.model.StudentAccount;
import com.smartlibrary.app.network.ApiService;
import com.smartlibrary.app.network.dto.StudentAccountBody;
import com.smartlibrary.app.network.dto.UserResponse;
import com.smartlibrary.app.repository.RepoCallback;
import com.smartlibrary.app.repository.UserAccountRepository;

import java.util.Arrays;

/** {@code POST /api/v1/users} (ADMIN, HTTP Basic do interceptor gắn). Không log body. */
public final class RemoteUserAccountRepository implements UserAccountRepository {
    private final ApiService api;
    private final RemoteCalls calls;

    public RemoteUserAccountRepository(ApiService api, RemoteCalls calls) {
        this.api = api;
        this.calls = calls;
    }

    @Override
    public void createStudentAccount(long studentId, String username, char[] password, RepoCallback<StudentAccount> cb) {
        final StudentAccountBody body;
        try {
            body = new StudentAccountBody(username, password, studentId);
        } finally {
            Arrays.fill(password, '\0');
        }
        calls.enqueueData(api.createUser(body), RemoteUserAccountRepository::toAccount, r -> {
            body.wipe();
            cb.onResult(r);
        });
    }

    static StudentAccount toAccount(UserResponse d) {
        if (d.id == null || d.username == null) throw new IllegalStateException("user incomplete");
        return new StudentAccount(d.id, d.username, d.role, d.status, d.studentId);
    }
}
