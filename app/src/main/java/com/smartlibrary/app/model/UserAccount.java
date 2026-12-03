package com.smartlibrary.app.model;

/** Tài khoản đăng nhập ứng dụng (không chứa mật khẩu). */
public class UserAccount {
    public String loginId;
    public String displayName;
    public Role role;
    /** Với USER: mã bạn đọc gắn với tài khoản. */
    public String readerId;
    public String staffCode;
    public String desk;
    public String shift;
    /** Chỉ khi đăng nhập qua Backend: users.id, users.status, students.id (null với ADMIN). */
    public Long userId;
    public String status;
    public Long studentId;
    /** true = phiên xác thực qua Backend thật (HTTP Basic), false = Chế độ Demo. */
    public boolean remote;

    public UserAccount copy() {
        UserAccount a = new UserAccount();
        a.loginId = loginId; a.displayName = displayName; a.role = role; a.readerId = readerId;
        a.staffCode = staffCode; a.desk = desk; a.shift = shift;
        a.userId = userId; a.status = status; a.studentId = studentId; a.remote = remote;
        return a;
    }
}
