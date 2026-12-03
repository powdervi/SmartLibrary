package com.smartlibrary.app.model;

/** Bạn đọc (sinh viên) — bản ghi MySQL phía Backend. */
public class Reader {
    public String id;
    public String studentCode;
    public String fullName;
    public String email;
    public String phone;
    public String faculty;
    public String cohort;
    public String cardId;
    /** Trường suy diễn do Backend trả kèm. */
    public CardStatus cardStatus;
    public int activeLoans;
    public long debt;
    // ---- Trường của Backend thật (students) ----
    /** ISO yyyy-MM-dd. */
    public String dateOfBirth;
    public String classDepartment;
    public String avatarUrl;
    /** users.id nếu hồ sơ đã liên kết tài khoản đăng nhập. */
    public Long userId;
    public String createdAt;
    public String updatedAt;

    public String initials() {
        if (fullName == null || fullName.trim().isEmpty()) return "?";
        String[] p = fullName.trim().split("\\s+");
        if (p.length == 1) return p[0].substring(0, 1).toUpperCase();
        return (p[p.length - 2].substring(0, 1) + p[p.length - 1].substring(0, 1)).toUpperCase();
    }

    public Reader copy() {
        Reader r = new Reader();
        r.id = id; r.studentCode = studentCode; r.fullName = fullName; r.email = email; r.phone = phone;
        r.faculty = faculty; r.cohort = cohort; r.cardId = cardId; r.cardStatus = cardStatus;
        r.activeLoans = activeLoans; r.debt = debt;
        r.dateOfBirth = dateOfBirth; r.classDepartment = classDepartment; r.avatarUrl = avatarUrl;
        r.userId = userId; r.createdAt = createdAt; r.updatedAt = updatedAt;
        return r;
    }
}
