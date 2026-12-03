package com.smartlibrary.app.repository.remote;

import com.smartlibrary.app.model.Result;
import com.smartlibrary.app.model.Role;
import com.smartlibrary.app.model.UserAccount;
import com.smartlibrary.app.network.ApiService;
import com.smartlibrary.app.network.CredentialStore;
import com.smartlibrary.app.network.dto.AccountResponse;
import com.smartlibrary.app.repository.AuthRepository;
import com.smartlibrary.app.repository.RepoCallback;
import com.smartlibrary.app.utils.SessionManager;

/**
 * Đăng nhập thật: GET /api/v1/auth/me với {@code Authorization: Basic}. Vai trò lấy từ Backend.
 * Credentials chỉ được lưu (trong bộ nhớ) SAU KHI Backend xác thực thành công.
 */
public class RemoteAuthRepository implements AuthRepository {
    public static final String UNSUPPORTED_ROLE = "UNSUPPORTED_ROLE";

    private final ApiService api;
    private final CredentialStore store;
    private final SessionManager session;
    /** Lời gọi đăng nhập: 401 là "sai thông tin", không phải "phiên hết hạn". */
    private final RemoteCalls loginCalls = new RemoteCalls(null);

    public RemoteAuthRepository(ApiService api, CredentialStore store, SessionManager session) {
        this.api = api;
        this.store = store;
        this.session = session;
    }

    @Override
    public void login(String username, String password, Role demoRoleIgnored, RepoCallback<UserAccount> cb) {
        String user = username == null ? "" : username.trim();
        String header = CredentialStore.basic(user, password == null ? "" : password);
        // Đăng nhập lại: bỏ phiên cũ trước, không để credentials cũ đi kèm request nào.
        store.clear();
        session.end();
        loginCalls.enqueueData(api.me(header), a -> a, (Result<AccountResponse> r) -> {
            if (!r.isOk()) { cb.onResult(Result.httpFail(r.httpStatus, r.code, r.message, r.fieldErrors)); return; }
            AccountResponse a = r.data;
            Role role = Role.fromBackend(a.role);
            if (role == null) {
                cb.onResult(Result.fail(UNSUPPORTED_ROLE, "Vai trò tài khoản không được ứng dụng hỗ trợ."));
                return;
            }
            if (!"ACTIVE".equals(a.status)) {
                boolean locked = "LOCKED".equals(a.status);
                cb.onResult(Result.fail(locked ? "ACCOUNT_LOCKED" : "ACCOUNT_DISABLED",
                        locked ? "Tài khoản đã bị khóa. Liên hệ quản trị viên." : "Tài khoản không ở trạng thái hoạt động."));
                return;
            }
            UserAccount u = new UserAccount();
            u.remote = true;
            u.loginId = a.username;
            u.displayName = a.username;
            u.role = role;
            u.userId = a.id;
            u.status = a.status;
            u.studentId = a.studentId;
            u.readerId = a.studentId == null ? null : String.valueOf(a.studentId);
            store.set(header);
            if (role == Role.USER) loadStudentName(u, cb);
            else finish(u, cb);
        });
    }

    /** Lấy họ tên từ GET /students/me để hiển thị; lỗi (trừ 401) không chặn đăng nhập. */
    private void loadStudentName(UserAccount u, RepoCallback<UserAccount> cb) {
        loginCalls.enqueueData(api.myStudentProfile(), s -> s, r -> {
            if (!r.isOk() && r.httpStatus == 401) {
                store.clear();
                cb.onResult(Result.httpFail(r.httpStatus, r.code, r.message, r.fieldErrors));
                return;
            }
            if (r.isOk() && r.data.fullName != null && !r.data.fullName.trim().isEmpty()) {
                u.displayName = r.data.fullName.trim();
            }
            finish(u, cb);
        });
    }

    private void finish(UserAccount u, RepoCallback<UserAccount> cb) {
        session.start(u);
        cb.onResult(Result.ok(u.copy()));
    }

    @Override
    public void logout() {
        store.clear();
        session.end();
    }
}
