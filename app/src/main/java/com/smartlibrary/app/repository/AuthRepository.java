package com.smartlibrary.app.repository;

import com.smartlibrary.app.model.Role;
import com.smartlibrary.app.model.UserAccount;
import com.smartlibrary.app.repository.RepoCallback;

/**
 * Remote: GET /api/v1/auth/me (HTTP Basic). Không có endpoint login/logout trên Backend:
 * đăng xuất = xóa credentials và phiên ở client.
 */
public interface AuthRepository {
    /**
     * @param demoRole chỉ Chế độ Demo dùng để chọn tài khoản mẫu; bản Remote BỎ QUA tham số này,
     *                 vai trò luôn lấy từ phản hồi Backend.
     */
    void login(String username, String password, Role demoRole, RepoCallback<UserAccount> cb);

    void logout();
}
