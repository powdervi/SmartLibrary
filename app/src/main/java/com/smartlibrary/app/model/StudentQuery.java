package com.smartlibrary.app.model;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Tham số tìm kiếm GET /api/v1/students (ADMIN).
 * Sort chỉ nhận field Backend cho phép (StudentService.SORTABLE); field khác bị từ chối ngay ở client.
 */
public final class StudentQuery {
    public static final Set<String> SORTABLE = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList("studentCode", "fullName", "classDepartment", "createdAt")));
    public static final int DEFAULT_SIZE = 20;

    public String keyword;
    public String classDepartment;
    /** true = đã liên kết tài khoản đăng nhập, false = chưa, null = tất cả. */
    public Boolean hasAccount;
    public int page;
    public int size = DEFAULT_SIZE;
    /** "field,asc|desc"; null = mặc định của Backend (createdAt,desc). */
    public String sort;
    /** Chỉ Chế độ Demo: bộ lọc cũ all | card | nocard. Không gửi lên Backend. */
    public String demoFilter;

    public static boolean isValidSort(String sort) {
        if (sort == null) return true;
        String[] p = sort.split(",");
        if (p.length < 1 || p.length > 2 || !SORTABLE.contains(p[0])) return false;
        return p.length == 1 || p[1].equalsIgnoreCase("asc") || p[1].equalsIgnoreCase("desc");
    }

    public StudentQuery copy() {
        StudentQuery q = new StudentQuery();
        q.keyword = keyword; q.classDepartment = classDepartment; q.hasAccount = hasAccount;
        q.page = page; q.size = size; q.sort = sort; q.demoFilter = demoFilter;
        return q;
    }
}
